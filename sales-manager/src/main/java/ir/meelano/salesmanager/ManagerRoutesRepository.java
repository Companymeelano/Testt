package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Raw stored route assignments; no date parsing, live location or completion inference. */
final class ManagerRoutesRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 200;
    private final ConnectionFactory factory;
    ManagerRoutesRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Route {
        final long id;
        final String date, visitorId, visitorName, routeId, routeName, city, region, quarter;
        Route(ResultSet r) throws Exception {
            id = r.getLong("ID");
            if (r.wasNull() || id <= 0) throw new SQLException("Invalid route assignment id");
            date = r.getString("Date_"); visitorId = r.getString("VisRdf"); visitorName = r.getString("vis_name");
            routeId = r.getString("MasirRdf"); routeName = r.getString("route_name"); city = r.getString("CityRdf");
            region = r.getString("RegionRdf"); quarter = r.getString("QuarterID");
        }
    }
    List<Route> list() throws Exception {
        List<Route> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.route_assignments}");
             ResultSet rows = st.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Route(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
