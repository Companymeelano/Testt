package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only excerpts of shared chat; does not retrieve attachments or send messages. */
final class ManagerMessagesRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 100;
    private final ConnectionFactory factory;
    ManagerMessagesRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Message {
        final long id;
        final String sender, displayName, kind, createdAt, excerpt;
        final boolean pinned, truncated;
        Message(ResultSet r) throws Exception {
            id = r.getLong("id");
            if (r.wasNull() || id <= 0) throw new SQLException("Invalid message id");
            sender = r.getString("sender"); displayName = r.getString("display_name");
            kind = r.getString("kind"); createdAt = r.getString("created_at"); excerpt = r.getString("body_excerpt");
            pinned = r.getBoolean("pinned");
            if (r.wasNull()) throw new SQLException("Missing pinned flag");
            truncated = r.getBoolean("truncated");
            if (r.wasNull() || (truncated && excerpt == null)) throw new SQLException("Invalid truncation flag");
        }
    }
    List<Message> list() throws Exception {
        List<Message> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.recent_messages}");
             ResultSet rows = st.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Message(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
