CREATE TABLE contacts (
    import_id VARCHAR(40) NOT NULL,
    contact_id INTEGER NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    source_system VARCHAR(40) NOT NULL,
    PRIMARY KEY (import_id, contact_id)
);
