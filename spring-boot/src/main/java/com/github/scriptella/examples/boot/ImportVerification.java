package com.github.scriptella.examples.boot;

import java.sql.SQLException;
import java.util.List;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import scriptella.execution.EtlExecutorException;

@Component
@Order(1)
@ConditionalOnProperty(name = "import.verify", havingValue = "true")
class ImportVerification implements ApplicationRunner {
    private final ContactImportService imports;
    private final JdbcTemplate jdbc;
    private final HikariDataSource pool;
    private final TransactionTemplate transaction;
    private final String sourceSystem;

    ImportVerification(ContactImportService imports, JdbcTemplate jdbc, HikariDataSource pool,
                       PlatformTransactionManager transactions,
                       @Value("${import.source-system}") String sourceSystem) {
        this.imports = imports;
        this.jdbc = jdbc;
        this.pool = pool;
        this.transaction = new TransactionTemplate(transactions);
        this.sourceSystem = sourceSystem;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        expectImport("startup");
        expectPoolIdle();

        imports.importContacts("on-demand");
        expectImport("on-demand");
        expectPoolIdle();

        var executor = imports.executorFor("reused");
        executor.execute();
        expectImport("reused");
        expectPoolIdle();
        expect(2, jdbc.update("DELETE FROM contacts WHERE import_id = 'reused'"), "reset for rerun");
        executor.execute();
        expectImport("reused");
        expectPoolIdle();

        jdbc.update("INSERT INTO contacts VALUES ('failed', 2, 'PREEXISTING', 'seed')");
        try {
            imports.importContacts("failed");
            throw new IllegalStateException("Expected Scriptella to propagate duplicate-key failure");
        } catch (EtlExecutorException failure) {
            SQLException sql = findSqlCause(failure);
            expect("23505", sql.getSQLState(), "duplicate-key SQL state");
            System.out.println("Caller received EtlExecutorException with SQLState " + sql.getSQLState());
        }
        expectPoolIdle();
        expect(List.of(new Contact(2, "PREEXISTING", "seed")), rows("failed"), "rollback of first CSV row");
        imports.importContacts("recovery");
        expectImport("recovery");
        expectPoolIdle();

        jdbc.execute("CREATE TABLE transaction_probe (id INTEGER PRIMARY KEY)");
        // Prepare before opening the Spring transaction so this probe focuses on execution.
        var insideTransaction = imports.executorFor("inside-spring");
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO transaction_probe VALUES (1)");
            expect(1, pool.getHikariPoolMXBean().getActiveConnections(), "Spring checkout");
            try {
                insideTransaction.execute();
            } catch (EtlExecutorException failure) {
                throw new IllegalStateException("ETL failed inside Spring transaction", failure);
            }
            expect(1, pool.getHikariPoolMXBean().getActiveConnections(), "ETL checkout returned");
            status.setRollbackOnly();
        });
        expectPoolIdle();
        expect(0, jdbc.queryForObject("SELECT COUNT(*) FROM transaction_probe", Integer.class),
                "Spring marker rolled back");
        expectImport("inside-spring");
        expectPoolIdle();
        System.out.println("All checks passed: startup, on demand, executor reuse, rollback,"
                + " connection return, recovery and separate Spring/ETL transactions");
    }

    private List<Contact> rows(String importId) {
        return jdbc.query("""
                SELECT contact_id, display_name, source_system
                FROM contacts WHERE import_id = ? ORDER BY contact_id
                """, (rs, row) -> new Contact(rs.getInt(1), rs.getString(2), rs.getString(3)), importId);
    }

    private void expectImport(String importId) {
        expect(List.of(new Contact(1, "ADA LOVELACE", sourceSystem),
                       new Contact(2, "GRACE HOPPER", sourceSystem)), rows(importId), importId);
    }

    private void expectPoolIdle() {
        expect(0, pool.getHikariPoolMXBean().getActiveConnections(), "active pool checkouts");
    }

    private static SQLException findSqlCause(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                return sql;
            }
        }
        throw new IllegalStateException("Missing JDBC exception", failure);
    }

    private static void expect(Object expected, Object actual, String check) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(check + " expected " + expected + " but got " + actual);
        }
    }

    private record Contact(int id, String name, String sourceSystem) {}
}
