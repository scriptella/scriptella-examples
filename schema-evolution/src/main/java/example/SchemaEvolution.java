package example;

import java.util.Map;
import scriptella.execution.EtlExecutor;
import scriptella.execution.EtlExecutorException;

public final class SchemaEvolution {
    public static void main(String[] args) throws EtlExecutorException {
        upgrade(args.length == 0 ? "jdbc:h2:./target/accounts" : args[0]);
    }

    public static void upgrade(String jdbcUrl) throws EtlExecutorException {
        EtlExecutor.newExecutor(
                SchemaEvolution.class.getResource("/schema-evolution.etl.xml"),
                Map.of("dbUrl", jdbcUrl)
        ).execute();
    }
}
