package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only visitor-submitted customer requests, not confirmed customers or sales. */
final class ManagerCustomerRequestsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 200;
    static final class Request {
        final long id;
        final String visitorUsername, visitorName, customerName, status, createdAt;
        Request(ResultSet row) throws SQLException {
            id = row.getLong("id");
            if (row.wasNull() || id <= 0) throw new SQLException("Invalid request id");
            visitorUsername = row.getString("visitor_username"); visitorName = row.getString("visitor_name");
            customerName = row.getString("customer_name"); status = row.getString("status"); createdAt = row.getString("created_at");
        }
    }
    private final ConnectionFactory factory;
    ManagerCustomerRequestsRepository(ConnectionFactory factory) { this.factory = factory; }
    List<Request> list() throws Exception {
        List<Request> result = new ArrayList<>();
        try (Connection connection = factory.open();
             CallableStatement statement = connection.prepareCall("{call meelano_sales_manager.recent_customer_requests}")) {
            statement.setQueryTimeout(15);
            try (ResultSet rows = statement.executeQuery()) {
                long previous = Long.MAX_VALUE; boolean first = true;
                while (rows.next()) {
                    if (result.size() == LIMIT) throw new SQLException("Too many customer requests");
                    Request request = new Request(rows);
                    if (!first && request.id >= previous) throw new SQLException("Invalid request ordering");
                    first = false; previous = request.id; result.add(request);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }
}
