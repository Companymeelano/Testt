package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only bounded excerpts; null and truncated reports remain distinguishable. */
final class ManagerDayReportsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 100;
    private final ConnectionFactory factory;
    ManagerDayReportsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Report {
        final long id;
        final String visitor, visitorId, createdAt, excerpt;
        final boolean truncated;
        Report(ResultSet r) throws Exception {
            id = r.getLong("id");
            if (r.wasNull() || id <= 0) throw new SQLException("Invalid report id");
            visitor = r.getString("visitor_username"); visitorId = r.getString("visitor_id");
            createdAt = r.getString("created_at"); excerpt = r.getString("report_excerpt");
            truncated = r.getBoolean("truncated");
            if (r.wasNull() || (truncated && excerpt == null)) throw new SQLException("Invalid truncation flag");
        }
    }
    List<Report> list() throws Exception {
        List<Report> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.recent_day_reports}");
             ResultSet rows = st.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Report(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
