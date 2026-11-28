package ir.meelano.windowsinvoice.data;

import ir.meelano.windowsinvoice.AtiranGateway;
import ir.meelano.windowsinvoice.DemoAtiranGateway;

import java.util.List;

/**
 * Gateway selection order: the SQL profile saved on this Windows account together with the
 * signed-in Atiran session. Without a session the application stays in demo mode;
 * an authenticated session is bound to the endpoint on which it was verified.
 */
public final class GatewayFactory {
    private GatewayFactory() { }

    /** Environment/demo gateway, used before an Atiran login exists (first run, setup). */
    public static AtiranGateway create() {
        return create(null);
    }

    /** Live gateway from the saved endpoint profile; demo while no Atiran session is signed in. */
    public static AtiranGateway create(AtiranLogin.Session session) {
        if (session == null) return new DemoAtiranGateway();
        return create(WindowsSqlSettings.candidates(), session);
    }

    private static AtiranGateway create(List<WindowsSqlSettings.Endpoint> endpoints,
                                        AtiranLogin.Session session) {
        if (session != null && endpoints != null) {
            boolean writes = writesEnabled();
            for (WindowsSqlSettings.Endpoint endpoint : endpoints) {
                try {
                    return AtiranSqlGateway.fromProfile(endpoint, session, writes);
                } catch (RuntimeException ignored) {
                    // Try the other saved route (LAN ↔ WAN) before falling back.
                }
            }
        }
        throw new IllegalStateException("سرور ورود آتیران دیگر در تنظیمات اتصال وجود ندارد؛ دوباره وارد شوید.");
    }

    /** Real invoice writes stay behind the explicit local switch. */
    public static boolean writesEnabled() {
        String value = System.getenv("ATIRAN_ALLOW_INVOICE_WRITES");
        return value != null && "true".equalsIgnoreCase(value.trim());
    }
}
