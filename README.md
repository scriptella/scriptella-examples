scriptella-examples
===================

Scriptella ETL usage examples

Scriptella requires Java 17 or newer. See each example for its database version.

The [schema evolution example](schema-evolution/) uses Scriptella 1.8.0 and H2
to initialize and incrementally upgrade a database using its stored schema version.

The [Spring Boot example](spring-boot/) demonstrates a Java-configured CSV
import using Scriptella 1.7.0 and the application DataSource.

The [CoilBase contact import microservice](coilbase/) demonstrates how to build
a lightweight ETL service using Jex, embedded Scriptella, and Jdbi with a shared
database connection pool. It accepts incremental CSV imports over HTTP and
requires Java 21 or newer.

The [Spring XML example](spring/) covers legacy configuration and uses
Scriptella 1.6 from the published `org.scriptella` Maven coordinates.

The [SQLite → PostgreSQL example](https://github.com/scriptella/scriptella-etl/tree/master/samples/sqlite-to-postgresql)
is maintained with the Scriptella source and requires Scriptella 1.6 or newer.
