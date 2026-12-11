package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Guarded visit results; never retrieves coordinates or notes. */
final class ManagerVisitsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 200;
    private final ConnectionFactory factory;
    ManagerVisitsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Visit {
        final long id;
        final String visitor, customer, result, createdAt;
        Visit(ResultSet r) throws Exception {
            id = r.getLong("id");
            if (r.wasNull() || id <= 0) throw new SQLException("Invalid visit id");
            visitor = r.getString("visitor_username"); customer = r.getString("customer_name");
            result = r.getString("result"); createdAt = r.getString("created_at");
        }
    }
    List<Visit> list() throws Exception {
        List<Visit> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.recent_visits}");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Visit(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
