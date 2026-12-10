package ir.meelano.salesmanager;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** Driver-compatible, read-only connection probe; jTDS 1.3.1 does not implement Connection.isValid. */
final class SqlConnectionCheck {
    private SqlConnectionCheck() { }
    static void verify(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(8);
            statement.execute("SELECT 1");
        }
    }
}
