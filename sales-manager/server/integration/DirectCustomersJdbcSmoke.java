package ir.meelano.salesmanager;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Only for the disposable SQL fixture; exercises permissions without contract procedures. */
public final class DirectCustomersJdbcSmoke {
    public static void main(String[] args) throws Exception {
        Class.forName("net.sourceforge.jtds.jdbc.Driver");
        String password = System.getenv("SYNTHETIC_SQL_PASSWORD");
        ManagerCustomersRepository repo = new ManagerCustomersRepository(() -> {
            Properties props = new Properties(); props.setProperty("user", "synth_manager"); props.setProperty("password", password);
            return DriverManager.getConnection("jdbc:jtds:sqlserver://127.0.0.1:1433/arena_sales_synthetic;loginTimeout=5;socketTimeout=30;", props);
        });
        if (args.length != 1) throw new IllegalArgumentException();
        if ("denied".equals(args[0])) {
            try { repo.list(); throw new AssertionError("Direct SELECT unexpectedly allowed"); }
            catch (SQLException expected) { if (expected.getErrorCode() != 229) throw expected; }
        } else if ("allowed".equals(args[0])) {
            java.util.List<ManagerCustomersRepository.Customer> customers = repo.list();
            if (customers.size() != 1 || customers.get(0).id != 21 || !"C1".equals(customers.get(0).code))
                throw new AssertionError("Unexpected customer data");
        } else throw new IllegalArgumentException();
    }
}
