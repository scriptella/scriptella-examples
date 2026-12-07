# Contact import microservice

Jex accepts CSV uploads over HTTP. Scriptella parses the CSV, binds columns to
SQL parameters, trims names, lowercases email addresses, and merges contacts
by ID. CoilBase wires the application and owns its database pool. Jdbi reads
the accumulated contacts for the JSON endpoint.

CoilBase is a lightweight, SQL-first Java application foundation that offers
Spring Boot-inspired simplicity with explicit constructor-based wiring.
Combined with Jex and Scriptella, it provides a small stack for building
standalone ETL microservices.

## Run

Use JDK 21 and Maven. The example uses Scriptella 1.7.0 from Maven Central,
CoilBase Jex 0.1.0 from the PVR Labs Maven repository, Avaje Jex 3.6,
HikariCP 7.1.0, and H2 2.5.252.

From this directory:

```sh
mvn clean package
java -jar target/contacts-import.jar
```

Keep the JAR next to its `lib/` directory. The service binds to `127.0.0.1:8080`
and accepts a different port through the `PORT` environment variable. The
in-memory database starts empty on each process run.

## Import contacts

In another terminal, from the same directory:

```sh
curl -fsS -H 'Content-Type: text/csv' --data-binary @samples/contacts-1.csv \
  http://127.0.0.1:8080/contacts/import
curl -fsS http://127.0.0.1:8080/contacts
curl -fsS -H 'Content-Type: text/csv' --data-binary @samples/contacts-2.csv \
  http://127.0.0.1:8080/contacts/import
curl -fsS http://127.0.0.1:8080/contacts
```

The POST requests return HTTP 200 with `rowsRead` and `rowsAffected` both
equal to 3 on the first import and 2 on the second. An update counts as a row
affected. The first GET returns three contacts, including Daniel at
`daniel@example.com`. The second GET returns:

```json
[
  {"id":101,"name":"Maria Chen","email":"maria@example.com"},
  {"id":102,"name":"Daniel Rivera","email":"daniel.rivera@example.com"},
  {"id":103,"name":"Sofia Patel","email":"sofia@example.com"},
  {"id":104,"name":"Lucas Martin","email":"lucas@example.com"}
]
```

Send UTF-8 CSV with the `id,name,email` header as the raw request body. The
upload limit is 1 MiB, including for requests without a Content-Length header.
Empty bodies return 400, other media types return 415, and oversized bodies
return 413.

## Check rollback

After the two imports, send a CSV that first updates Maria and then violates
the database's positive-ID constraint:

```sh
curl -sSi -H 'Content-Type: text/csv' --data-binary @- \
  http://127.0.0.1:8080/contacts/import <<'CSV'
id,name,email
101,Maria Chen,rolled.back@example.com
-1,Invalid Contact,invalid@example.com
CSV
curl -fsS http://127.0.0.1:8080/contacts
curl -fsS -H 'Content-Type: text/csv' --data-binary @samples/contacts-2.csv \
  http://127.0.0.1:8080/contacts/import
```

The failing import returns 422 with `{"error":"import_failed"}`. Scriptella
can emit a warning about rollback on the read-only CSV connection. GET still
returns the same four contacts with Maria at `maria@example.com`, and the
next import succeeds. Use `mvn dependency:tree -Dscope=runtime` to inspect the
runtime dependencies. The tree contains no Spring dependencies.

## Resource and transaction ownership

The service writes each bounded upload to a uniquely named temporary file and
attempts to delete it when Scriptella finishes, including on failure.
Cleanup failures are logged without changing the import response. The packaged ETL
receives only the server-generated file URL and the shared HikariCP DataSource
as executor parameters. The example-local `GenericDriver` adapter borrows one
connection for Scriptella, which commits or rolls back and returns the
connection to the pool. Jdbi borrows its own connection for reads. The example
uses one pooled connection, so successful reads immediately after a POST also
exercise connection return. The upsert uses H2's `MERGE … KEY` syntax.

Scriptella drivers also cover other delimited text formats, JSON, Excel, and
additional data sources. Supporting a different input can involve changing the
ETL definition and adding the appropriate driver dependencies. Parsing and
mapping stay in Scriptella. Binary formats may require different HTTP payload
handling. This service exposes the predefined CSV import only.
