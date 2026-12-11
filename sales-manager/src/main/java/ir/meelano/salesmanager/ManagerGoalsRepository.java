package ir.meelano.salesmanager;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Raw goal definitions. This does not calculate achievement or interpret scope. */
final class ManagerGoalsRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final int LIMIT = 200;
    private final ConnectionFactory factory;
    ManagerGoalsRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Goal {
        final long id;
        final String visitorId, visitorName, periodId, active, customerGroup, productGroup, inventory;
        final String province, city, region, path, system, quarter;
        final BigDecimal amount, quantity;
        Goal(ResultSet r) throws Exception {
            id = r.getLong("rdf");
            if (r.wasNull() || id <= 0) throw new SQLException("Invalid goal id");
            visitorId = r.getString("vis_rdf"); visitorName = r.getString("vis_name");
            periodId = r.getString("baze_rdf"); active = r.getString("Active");
            amount = r.getBigDecimal("mab"); quantity = r.getBigDecimal("ted");
            customerGroup = r.getString("CustomerGroupRdf"); productGroup = r.getString("KalaGroupRdf");
            inventory = r.getString("InventoryID"); province = r.getString("ProvinceID"); city = r.getString("CityID");
            region = r.getString("RegionID"); path = r.getString("PathID"); system = r.getString("SysID"); quarter = r.getString("QuarterID");
        }
    }
    List<Goal> list() throws Exception {
        List<Goal> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.visitor_goals}");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new SQLException("Server returned more than the supported limit");
                out.add(new Goal(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
