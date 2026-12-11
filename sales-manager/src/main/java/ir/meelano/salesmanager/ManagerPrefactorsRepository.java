package ir.meelano.salesmanager;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Reads only through the experimental server-authorized contract; never issues table SQL. */
final class ManagerPrefactorsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int SERVER_LIMIT = 200;
    private final ConnectionFactory connections;

    ManagerPrefactorsRepository(ConnectionFactory connections) { this.connections = connections; }

    static final class Prefactor {
        final long id;
        final String visitorName, visitorId, customerName, customerCode, status, createdAt, reason;
        final BigDecimal total;
        final long itemCount;
        Prefactor(ResultSet r) throws Exception {
            id = r.getLong("id"); if (r.wasNull() || id <= 0) throw new SQLException("Invalid prefactor id");
            visitorName = r.getString("visitor_username"); visitorId = r.getString("visitor_id");
            customerName = r.getString("customer_name"); customerCode = r.getString("customer_code");
            total = r.getBigDecimal("grand_total"); status = r.getString("status"); createdAt = r.getString("created_at");
            reason = r.getString("approval_reason"); itemCount = r.getLong("item_count");
        }
    }
    static final class Item {
        final String name, unit;
        final BigDecimal quantity, price, amount;
        Item(ResultSet r) throws Exception {
            name = r.getString("product_name"); unit = r.getString("unit"); quantity = r.getBigDecimal("qty");
            price = r.getBigDecimal("price"); amount = r.getBigDecimal("amount");
        }
    }
    List<Prefactor> list() throws Exception { return page(null); }
    List<Prefactor> listBefore(long beforeId) throws Exception {
        if (beforeId <= 0) throw new IllegalArgumentException("Invalid page cursor");
        return page(beforeId);
    }
    private List<Prefactor> page(Long beforeId) throws Exception {
        List<Prefactor> out = new ArrayList<>();
        try (Connection connection = connections.open();
             CallableStatement statement = connection.prepareCall(beforeId == null
                     ? "{call meelano_sales_manager.list_prefactors}"
                     : "{call meelano_sales_manager.list_prefactors_before(?)}")) {
            if (beforeId != null) statement.setLong(1, beforeId);
            try (ResultSet rows = statement.executeQuery()) {
                long previous = beforeId == null ? Long.MAX_VALUE : beforeId;
                boolean first = beforeId == null;
                while (rows.next()) {
                    if (out.size() == SERVER_LIMIT) throw new SQLException("Page exceeds supported limit");
                    Prefactor row = new Prefactor(rows);
                    if ((!first && row.id >= previous)) throw new SQLException("Invalid page order");
                    first = false; previous = row.id; out.add(row);
                }
            }
        }
        return Collections.unmodifiableList(out);
    }
    /** Returns null only for an authorized, successful lookup with no matching record. */
    Prefactor findById(long id) throws Exception {
        if (id <= 0) throw new IllegalArgumentException("Invalid prefactor id");
        try (Connection connection = connections.open();
             CallableStatement statement = connection.prepareCall("{call meelano_sales_manager.find_prefactor(?)}")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                Prefactor result = new Prefactor(rows);
                if (result.id != id || rows.next()) throw new SQLException("Invalid lookup result");
                return result;
            }
        }
    }
    List<Item> items(long prefactorId) throws Exception {
        if (prefactorId <= 0) throw new IllegalArgumentException("Invalid prefactor id");
        List<Item> out = new ArrayList<>();
        try (Connection connection = connections.open();
             CallableStatement statement = connection.prepareCall("{call meelano_sales_manager.prefactor_items(?)}")) {
            statement.setLong(1, prefactorId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) out.add(new Item(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
