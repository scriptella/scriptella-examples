package org.scriptella.examples.contactsimport;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;
import scriptella.execution.EtlExecutor;
import scriptella.execution.ExecutionReport;

final class ContactImporter {
    private static final System.Logger LOG = System.getLogger(ContactImporter.class.getName());

    private final DataSource dataSource;
    private final URL script = Objects.requireNonNull(
            ContactImporter.class.getResource("/etl/contacts.etl.xml"), "Missing contacts ETL resource");

    ContactImporter(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    ExecutionReport importCsv(byte[] csv) throws IOException {
        var upload = Files.createTempFile("scriptella-contacts-", ".csv");
        try {
            Files.write(upload, csv);
            // Scriptella drivers support CSV, other delimited text, JSON, Excel, and more data sources.
            return EtlExecutor.newExecutor(script, Map.of(
                    PooledJdbcDriver.DATA_SOURCE, dataSource,
                    "csvUrl", upload.toUri().toASCIIString())).executeReport();
        } finally {
            try {
                Files.deleteIfExists(upload);
            } catch (IOException | SecurityException failure) {
                LOG.log(System.Logger.Level.WARNING, "Could not delete CSV upload " + upload, failure);
            }
        }
    }
}
