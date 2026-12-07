package org.scriptella.examples.contactsimport;

import java.sql.SQLException;
import java.util.Properties;
import javax.sql.DataSource;
import scriptella.jdbc.GenericDriver;
import scriptella.jdbc.JdbcConnection;
import scriptella.jdbc.JdbcException;
import scriptella.spi.ConnectionParameters;

/** Bridges Scriptella's JDBC adapter to the DataSource supplied to this executor. */
public final class PooledJdbcDriver extends GenericDriver {
    static final String DATA_SOURCE = "applicationDataSource";

    @Override
    protected JdbcConnection connect(ConnectionParameters parameters, Properties properties) throws SQLException {
        if (!(parameters.getContext().getParameter(DATA_SOURCE) instanceof DataSource dataSource)) {
            throw new JdbcException("Missing DataSource parameter: " + DATA_SOURCE);
        }

        var connection = dataSource.getConnection();
        try {
            return new JdbcConnection(connection, parameters);
        } catch (RuntimeException | Error failure) {
            // Scriptella owns the connection only after the wrapper is constructed.
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }
}
