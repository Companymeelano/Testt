package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Counts exact stored workflow statuses, with server-side authorization. */
final class ManagerAlertsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    private final ConnectionFactory factory;
    ManagerAlertsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Counts {
        final long total, pending, revision;
        Counts(long total, long pending, long revision) { this.total = total; this.pending = pending; this.revision = revision; }
    }
    private static long count(ResultSet r, String column) throws SQLException {
        long n = r.getLong(column);
        if (r.wasNull() || n < 0) throw new SQLException("Invalid alert count");
        return n;
    }
    Counts read() throws Exception {
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.prefactor_alert_counts}");
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) throw new SQLException("Missing alert counts");
            long total = count(rows, "total_count"), pending = count(rows, "pending_count"), revision = count(rows, "revision_count");
            if (revision > total || pending > total - revision || rows.next()) throw new SQLException("Invalid alert counts");
            return new Counts(total, pending, revision);
        }
    }
}
