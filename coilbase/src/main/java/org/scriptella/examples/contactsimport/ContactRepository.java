package org.scriptella.examples.contactsimport;

import java.util.List;
import pvrlabs.coilbase.RepositoryContext;

final class ContactRepository {
    private final RepositoryContext db;

    ContactRepository(RepositoryContext db) {
        this.db = db;
    }

    List<Contact> findAll() {
        return db.query("SELECT id, name, email FROM contacts ORDER BY id", query ->
                query.map((row, context) -> new Contact(row.getInt("id"), row.getString("name"),
                        row.getString("email"))).list());
    }

    record Contact(int id, String name, String email) {}
}
