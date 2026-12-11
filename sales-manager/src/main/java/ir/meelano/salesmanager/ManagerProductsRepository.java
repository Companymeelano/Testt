package ir.meelano.salesmanager;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Report of prefactor lines, including drafts; not a report of invoiced sales. */
final class ManagerProductsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 50;
    private final ConnectionFactory factory;
    ManagerProductsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Product {
        final String code, name, unit;
        final long lines, quantities, amounts;
        final BigDecimal quantitySum, amountSum;
        Product(ResultSet r) throws Exception {
            code = r.getString("product_code"); name = r.getString("product_name"); unit = r.getString("unit");
            lines = count(r, "line_count"); quantities = count(r, "quantity_count"); amounts = count(r, "amount_count");
            quantitySum = r.getBigDecimal("quantity_sum"); amountSum = r.getBigDecimal("amount_sum");
            if (lines <= 0 || quantities > lines || amounts > lines || (quantities == 0) != (quantitySum == null)
                    || (amounts == 0) != (amountSum == null)) throw new SQLException("Invalid product report");
        }
        private static long count(ResultSet r, String column) throws SQLException {
            long value = r.getLong(column);
            if (r.wasNull() || value < 0) throw new SQLException("Invalid count");
            return value;
        }
    }
    List<Product> list() throws Exception {
        List<Product> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.prefactor_products}");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Product(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
