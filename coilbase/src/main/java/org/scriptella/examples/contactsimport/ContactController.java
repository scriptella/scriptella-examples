package org.scriptella.examples.contactsimport;

import io.avaje.http.api.Controller;
import io.avaje.http.api.Get;
import io.avaje.http.api.Post;
import io.avaje.http.api.Produces;
import io.avaje.jex.http.Context;
import java.io.IOException;
import java.util.List;
import java.util.Map;

@Controller("/contacts")
public final class ContactController {
    private static final int MAX_CSV_BYTES = 1024 * 1024;

    private final ContactImporter importer;
    private final ContactRepository contacts;

    ContactController(ContactImporter importer, ContactRepository contacts) {
        this.importer = importer;
        this.contacts = contacts;
    }

    @Post("/import")
    @Produces(statusCode = 200)
    public void importContacts(Context ctx) throws IOException {
        String contentType = ctx.header("Content-Type");
        if (contentType == null || !"text/csv".equalsIgnoreCase(contentType.split(";", 2)[0].trim())) {
            ctx.status(415).json(Map.of("error", "expected_text_csv"));
            return;
        }
        if (ctx.contentLength() > MAX_CSV_BYTES) {
            ctx.status(413).json(Map.of("error", "csv_too_large"));
            return;
        }

        byte[] csv = ctx.bodyAsInputStream().readNBytes(MAX_CSV_BYTES + 1);
        if (csv.length > MAX_CSV_BYTES) {
            ctx.status(413).json(Map.of("error", "csv_too_large"));
            return;
        }
        if (csv.length == 0) {
            ctx.status(400).json(Map.of("error", "empty_csv"));
            return;
        }

        var report = importer.importCsv(csv);
        if (!report.isComplete()) {
            String sqlState = report.getError().getSqlState();
            boolean invalidData = sqlState != null && (sqlState.startsWith("22") || sqlState.startsWith("23"));
            ctx.status(invalidData ? 422 : 500).json(Map.of("error", "import_failed"));
            return;
        }
        var statistics = report.getStatistics();
        ctx.json(Map.of("rowsRead", statistics.getQueryRowsCount(),
                "rowsAffected", statistics.getUpdateCount()));
    }

    @Get
    public List<ContactRepository.Contact> listContacts() {
        return contacts.findAll();
    }
}
