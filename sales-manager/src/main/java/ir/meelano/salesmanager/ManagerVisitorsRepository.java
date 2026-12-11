package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Experimental read only; authorization is enforced by the server procedure. */
final class ManagerVisitorsRepository {
    static final int LIMIT = 200;
    interface ConnectionFactory { Connection open() throws Exception; }
    private final ConnectionFactory factory;
    ManagerVisitorsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Visitor {
        final long id;
        final String name, active;
        Visitor(ResultSet r) throws Exception {
            id = r.getLong("vis_rdf"); name = r.getString("vis_name"); active = r.getString("active");
        }
    }
    List<Visitor> list() throws Exception {
        List<Visitor> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.list_visitors}");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new IllegalStateException("Server returned more than the supported limit");
                out.add(new Visitor(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
