package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only customer directory through the guarded server contract. */
final class ManagerCustomersRepository {
    static final int LIMIT = 200;
    interface ConnectionFactory { Connection open() throws Exception; }
    private final ConnectionFactory factory;
    ManagerCustomersRepository(ConnectionFactory factory) { this.factory = factory; }
    static final class Customer {
        final long id;
        final String name, code, active;
        Customer(ResultSet r) throws Exception {
            id = r.getLong("SHMO"); name = r.getString("MONAME"); code = r.getString("code"); active = r.getString("active");
        }
    }
    List<Customer> list() throws Exception {
        List<Customer> out = new ArrayList<>();
        try (Connection c = factory.open();
             CallableStatement statement = c.prepareCall("{call meelano_sales_manager.list_customers}");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                if (out.size() == LIMIT) throw new IllegalStateException("Server returned more than the supported limit");
                out.add(new Customer(rows));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
