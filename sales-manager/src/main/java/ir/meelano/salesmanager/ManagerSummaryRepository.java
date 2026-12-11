package ir.meelano.salesmanager;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Summary of stored prefactors, not a measure of invoiced sales. */
final class ManagerSummaryRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    private final ConnectionFactory factory;
    ManagerSummaryRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Summary {
        final long totalCount, amountCount;
        final BigDecimal sum;
        Summary(long totalCount, long amountCount, BigDecimal sum) {
            this.totalCount = totalCount; this.amountCount = amountCount; this.sum = sum;
        }
    }
    Summary read() throws Exception {
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.prefactor_summary}");
             ResultSet r = st.executeQuery()) {
            if (!r.next()) throw new SQLException("Missing summary row");
            long count = r.getLong("total_count"); if (r.wasNull()) throw new SQLException("Missing count");
            long known = r.getLong("amount_count"); if (r.wasNull()) throw new SQLException("Missing amount count");
            BigDecimal sum = r.getBigDecimal("amount_sum");
            if (count < 0 || known < 0 || known > count || (known == 0 && sum != null) || (known > 0 && sum == null))
                throw new SQLException("Invalid summary");
            if (r.next()) throw new SQLException("Unexpected extra summary rows");
            return new Summary(count, known, sum);
        }
    }
}
