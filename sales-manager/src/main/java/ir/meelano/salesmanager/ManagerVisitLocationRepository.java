package ir.meelano.salesmanager;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Retrieves one stored visit location only after server authorization; never tracks a device. */
final class ManagerVisitLocationRepository {
    interface ConnectionFactory { Connection open() throws Exception; }
    static final class Coordinates {
        final double latitude, longitude;
        Coordinates(double latitude, double longitude) { this.latitude = latitude; this.longitude = longitude; }
    }
    private final ConnectionFactory factory;
    ManagerVisitLocationRepository(ConnectionFactory factory) { this.factory = factory; }
    /** Null means no record or incomplete coordinates, not a denial or connection error. */
    Coordinates get(long visitId) throws Exception {
        if (visitId <= 0) throw new IllegalArgumentException("Invalid visit id");
        try (Connection connection = factory.open();
             CallableStatement statement = connection.prepareCall("{call meelano_sales_manager.visit_coordinates(?)}")) {
            statement.setLong(1, visitId); statement.setQueryTimeout(15);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                long actual = rows.getLong("id"); boolean nullId = rows.wasNull();
                double lat = rows.getDouble("lat"); boolean nullLat = rows.wasNull();
                double lng = rows.getDouble("lng"); boolean nullLng = rows.wasNull();
                if (nullId || actual != visitId || rows.next()) throw new SQLException("Invalid visit location result");
                if (nullLat || nullLng) return null;
                if (!Double.isFinite(lat) || !Double.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180)
                    throw new SQLException("Invalid stored coordinates");
                return new Coordinates(lat, lng);
            }
        }
    }
}
