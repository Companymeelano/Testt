package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Diagnostic of the server-side test policy, not Atiran password authentication. */
final class ManagerAccessCheck {
    interface ConnectionFactory { Connection open() throws Exception; }
    private final ConnectionFactory factory;
    ManagerAccessCheck(ConnectionFactory factory) { this.factory = factory; }
    void verify() throws Exception {
        try (Connection c = factory.open();
             CallableStatement st = c.prepareCall("{call meelano_sales_manager.check_access}")) {
            st.setQueryTimeout(15);
            try (ResultSet r = st.executeQuery()) {
                if (!r.next()) throw new SQLException("Missing access check result");
                int version = r.getInt("contract_version");
                if (r.wasNull() || version != 1 || r.next()) throw new SQLException("Invalid access check result");
            }
        }
    }
}
