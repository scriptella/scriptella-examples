# Account schema evolution

This example uses Scriptella 1.8.0, H2 2.4.240 and Java 17 to initialize or
upgrade an Account database. Run it with one upgrade executor at a time.

## Run it

From this directory, with Java 17 and Maven:

```sh
mvn test
mvn compile exec:java
mvn compile exec:java
```

The first execution creates `target/accounts.mv.db` at schema version 3.
The second reads version 3 and skips all upgrade steps. To use a different
local H2 database, pass a JDBC URL such as
`-Dexec.args=jdbc:h2:./target/other-accounts`. The demo connects as `sa` with
an empty password. A fresh database must be empty. An existing version 1 or 2
database must already have the corresponding Account schema and version row.

[SchemaEvolution.java](src/main/java/example/SchemaEvolution.java) shows the
embedded Java entry point. It loads the ETL from the classpath and passes the
JDBC URL to `EtlExecutor`.

## How it works

[The ETL](src/main/resources/schema-evolution.etl.xml) uses one database
connection. It creates `schema_version` if needed and inserts version 0 only
when the singleton row is absent. The primary key and its check constraint
allow just one row. The example assumes versions 0 through 3. It does not
validate values outside that range. An application that may encounter an
invalid or newer schema version should check the value and fail explicitly
before running upgrades. One `SELECT` reads the starting version. Each nested
`<script>` evaluates its condition against that same query row, even after a
previous script updates the persisted version.

| Step | Changes |
| --- | --- |
| 0 → 1 | Create `Account` and insert one sample account. |
| 1 → 2 | Add `Suspended` with a default of false and add `EMail`. |
| 2 → 3 | Create `Account_Details`, copy each account's email into it, and drop the old email column. |

Each step writes its destination version as its final SQL statement. For
example, a run starting at version 1 executes both `version lt 2` and
`version lt 3`. Both conditions see 1. A later run reads the new persisted
version.

To add version 4, append a nested `<script if="version lt 4">` to the same
query. Put the SQL to bring a version 3 schema to version 4 inside it and
finish with `UPDATE schema_version SET version = 4 WHERE id = 1;`. Extend
the tests to cover the version 3 upgrade and verify data carried forward
from earlier versions.

## Failed upgrades on H2

A SQL error aborts the ETL before later steps run. H2 commits open
transactions when it creates a table, adds a column, or drops a column.
A rollback can therefore leave DDL and earlier committed data changes in
place while the version row still reports the last completed step.
[H2 CREATE TABLE](https://h2database.com/html/commands.html#create_table) ·
[H2 ALTER TABLE ADD](https://h2database.com/html/commands.html#alter_table_add) ·
[H2 ALTER TABLE DROP COLUMN](https://h2database.com/html/commands.html#alter_table_drop_column)

The test suite makes the second column addition fail and checks that the
first column persists, version 1 is still recorded, and the version 3 step
never starts. After a failure, inspect the schema, data and version together
before rerunning. Restore a known-good backup or repair the partial changes
to match the recorded version.
