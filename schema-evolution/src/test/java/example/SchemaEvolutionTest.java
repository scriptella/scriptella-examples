package example;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import scriptella.execution.EtlExecutor;
import scriptella.execution.EtlExecutorException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SchemaEvolutionTest {
    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private final String jdbcUrl = "jdbc:h2:mem:" + UUID.randomUUID();
    private Connection database;

    @Before
    public void openDatabase() throws SQLException {
        database = DriverManager.getConnection(jdbcUrl, "sa", "");
    }

    @After
    public void closeDatabase() throws SQLException {
        if (database != null) {
            database.close();
        }
    }

    @Test
    public void initializesFreshDatabaseAndLeavesDataAloneOnRerun() throws Exception {
        SchemaEvolution.upgrade(jdbcUrl);
        assertEquals(3, version());
        assertAccount(1, "user", "password", false, null);

        execute("UPDATE Account_Details SET EMail = 'user@host.com' WHERE Account_ID = 1");
        SchemaEvolution.upgrade(jdbcUrl);

        assertEquals(3, version());
        assertAccount(1, "user", "password", false, "user@host.com");
    }

    @Test
    public void upgradesFromVersion1() throws Exception {
        seedVersion1();

        SchemaEvolution.upgrade(jdbcUrl);

        assertEquals(3, version());
        assertAccount(7, "alice", "existing", false, null);
    }

    @Test
    public void upgradesFromVersion2AndMovesExistingEmail() throws Exception {
        seedVersion1();
        execute("ALTER TABLE Account ADD COLUMN Suspended BOOLEAN DEFAULT FALSE NOT NULL");
        execute("ALTER TABLE Account ADD COLUMN EMail VARCHAR(20)");
        execute("UPDATE Account SET Suspended = TRUE, EMail = 'alice@host.com' WHERE Account_ID = 7");
        execute("UPDATE schema_version SET version = 2");

        SchemaEvolution.upgrade(jdbcUrl);

        assertEquals(3, version());
        assertAccount(7, "alice", "existing", true, "alice@host.com");
        assertThrows(SQLException.class, () -> execute("UPDATE Account SET EMail = NULL"));
    }

    @Test
    public void nestedConditionStillSeesOriginalVersionAfterBothUpdates() throws Exception {
        seedVersion1();
        execute("CREATE TABLE observed_version (version INTEGER)");
        // Probe the same query row after the real steps have advanced the persisted version to 3.
        Path instrumented = temp.newFile("observe.etl.xml").toPath();
        try (InputStream resource = SchemaEvolution.class.getResourceAsStream("/schema-evolution.etl.xml")) {
            String etl = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
            Files.writeString(instrumented, etl.replace("</query>", """
                    <script if="version == 1">
                        INSERT INTO observed_version VALUES (?version);
                    </script>
                </query>"""));
        }

        EtlExecutor.newExecutor(instrumented.toUri().toURL(), Map.of("dbUrl", jdbcUrl)).execute();

        assertEquals(3, version());
        assertEquals(1, singleInt("SELECT version FROM observed_version"));
    }

    @Test
    public void failedUpgradeStopsLaterStepsButLeavesEarlierH2Ddl() throws Exception {
        seedVersion1();
        execute("ALTER TABLE Account ADD COLUMN EMail VARCHAR(20)");

        // Step 2 adds Suspended, then fails when it tries to add EMail again.
        EtlExecutorException failure = assertThrows(
                EtlExecutorException.class, () -> SchemaEvolution.upgrade(jdbcUrl));

        assertTrue(failure.getMessage(), failure.getMessage().contains("Duplicate column"));
        assertEquals(1, version());
        assertEquals(1, singleInt("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'SUSPENDED'
                """));
        assertEquals(0, singleInt("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'ACCOUNT_DETAILS'
                """));
    }

    private void seedVersion1() throws SQLException {
        execute("""
                CREATE TABLE schema_version (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    version INTEGER NOT NULL
                )
                """);
        execute("INSERT INTO schema_version VALUES (1, 1)");
        execute("CREATE TABLE Account (Account_ID INT PRIMARY KEY, Login VARCHAR(20), Password VARCHAR(20))");
        execute("INSERT INTO Account VALUES (7, 'alice', 'existing')");
    }

    private void assertAccount(int id, String login, String password, boolean suspended, String email)
            throws SQLException {
        try (Statement statement = database.createStatement();
             ResultSet rows = statement.executeQuery("""
                     SELECT A.Account_ID, A.Login, A.Password, A.Suspended, D.EMail
                     FROM Account A JOIN Account_Details D ON D.Account_ID = A.Account_ID
                     """)) {
            assertTrue(rows.next());
            assertEquals(id, rows.getInt("Account_ID"));
            assertEquals(login, rows.getString("Login"));
            assertEquals(password, rows.getString("Password"));
            assertEquals(suspended, rows.getBoolean("Suspended"));
            assertEquals(email, rows.getString("EMail"));
            assertFalse(rows.next());
        }
        assertEquals(1, singleInt("SELECT COUNT(*) FROM Account"));
        assertEquals(1, singleInt("SELECT COUNT(*) FROM Account_Details"));
    }

    private int version() throws SQLException {
        return singleInt("SELECT version FROM schema_version");
    }

    private int singleInt(String sql) throws SQLException {
        try (Statement statement = database.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            assertTrue(rows.next());
            int value = rows.getInt(1);
            assertFalse(rows.next());
            return value;
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = database.createStatement()) {
            statement.execute(sql);
        }
    }
}
