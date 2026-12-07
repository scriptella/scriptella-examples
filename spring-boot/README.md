# ETL with Spring Boot and Scriptella

Import two contacts from a packaged CSV into H2. Scriptella trims and uppercases
the names in SQL and writes an import ID and source system with each row. Spring
Boot creates the HikariCP DataSource and runs `schema.sql` before the startup import.

## Run the example

Install JDK 17 or newer and Maven. The example was tested with Temurin 17.0.15
and Maven 3.9.9. It uses Spring Boot 4.2.0, Spring Framework 7.1.0,
Scriptella 1.7.0, HikariCP 7.1.0 and H2 2.5.252.

Run these commands from the `spring-boot` directory.

```sh
mvn spring-boot:run
mvn clean package
java -jar target/scriptella-spring-boot-0.0.1-SNAPSHOT.jar
```

Each run prints `Startup contact import completed` and exits. The database is
in memory and lasts for the process. The startup import writes these rows:

| Import ID | Contact ID | Display name | Source system |
| --- | --- | --- | --- |
| startup | 1 | ADA LOVELACE | directory |
| startup | 2 | GRACE HOPPER | directory |

The [application runner](src/main/java/com/github/scriptella/examples/boot/ImportApplication.java)
calls the same [service](src/main/java/com/github/scriptella/examples/boot/ContactImportService.java)
that application code can invoke on demand with a new import ID.
Set `import.source-system` in `application.properties` or override it on the command line.
Scriptella binds both values as JDBC parameters along with the CSV fields.

## Verify the results

```sh
mvn spring-boot:run -Dspring-boot.run.arguments=--import.verify=true
java -jar target/scriptella-spring-boot-0.0.1-SNAPSHOT.jar --import.verify=true --import.source-system=packaged
```

The separate [verification runner](src/main/java/com/github/scriptella/examples/boot/ImportVerification.java)
checks the rows, the on-demand call, sequential reuse of an initialized executor
with fixed parameters, and recovery after failure. It also checks HikariCP
checkouts and transaction boundaries. Expect a CSV rollback warning and a line
reporting SQLState `23505` for the intentional duplicate key, followed by
`All checks passed:`. A verification mismatch fails the run.

Use a fresh initialized executor when parameters vary. Reusing an import ID
while its rows still exist causes a primary-key error. The example checks that
Scriptella rolls back the preceding insert and propagates the exception.

With the standard Boot DataSource, Scriptella acquires a separate connection
and commits or rolls back its own JDBC work. The verification rolls back an
enclosing Spring transaction and checks that the ETL rows remain. Spring holds
one connection during that call, so Scriptella needs a second available
connection. A single-connection or exhausted pool can cause an acquisition
timeout. The example sets a pool maximum of two for the probe. The verification
covers H2 and the standard Boot pool.

## Documentation

- [ETL with Spring Boot and Scriptella](https://scriptella.org/howto/spring-boot-etl.html)
- [Scriptella driver reference](https://scriptella.org/reference/drivers.html#spring)
- [ETL in Java with Scriptella](https://scriptella.org/howto/java-etl-scriptella.html)
