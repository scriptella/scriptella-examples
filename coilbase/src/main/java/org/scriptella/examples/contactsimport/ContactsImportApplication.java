package org.scriptella.examples.contactsimport;

import com.zaxxer.hikari.HikariDataSource;
import io.avaje.jex.Jex;
import javax.sql.DataSource;
import pvrlabs.coilbase.jex.CoilBaseJexApplication;

public final class ContactsImportApplication extends CoilBaseJexApplication {
    private HikariDataSource pool;

    @Override
    protected DataSource createPrimaryDataSource() {
        pool = new HikariDataSource();
        pool.setJdbcUrl("jdbc:h2:mem:contacts-import;DB_CLOSE_DELAY=-1");
        pool.setUsername("sa");
        pool.setMaximumPoolSize(1);
        pool.setConnectionTimeout(2_000);
        return pool;
    }

    @Override
    protected void registerRoutes(Jex jex) {
        jex.config(config -> config.host("127.0.0.1").health(false));
        db().executeScriptResource("schema.sql");

        var controller = new ContactController(new ContactImporter(pool), new ContactRepository(db()));
        jex.post("/contacts/import", controller::importContacts);
        jex.get("/contacts", controller::listContacts);
    }

    public static void main(String[] args) {
        new ContactsImportApplication().start();
    }
}
