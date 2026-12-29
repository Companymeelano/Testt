package ir.meelano.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Role defaults and authorization rules for the licensed all-in-one app. */
final class MeelanoAccessPolicy {
    private static final Set<String> LEGACY_FULL_MANAGER_PERMISSIONS = legacyManagerPermissions();
    static final String EXPLICIT_NO_PERMISSIONS = "__meelano_no_permissions__";

    private MeelanoAccessPolicy() { }

    /** Parses stored grants; the marker distinguishes an explicit empty profile from inheritance. */
    static Set<String> parsePermissions(String raw) {
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String part : raw.split("[,;\\s]+")) {
            String permission = part == null ? "" : part.trim();
            if (!permission.isEmpty() && !EXPLICIT_NO_PERMISSIONS.equals(permission)) out.add(permission);
        }
        return out;
    }

    static String permissionCsv(Set<String> permissions) {
        if (permissions == null || permissions.isEmpty()) return "";
        List<String> values = new ArrayList<>();
        for (String permission : permissions) {
            if (permission != null && !permission.trim().isEmpty()
                    && !EXPLICIT_NO_PERMISSIONS.equals(permission.trim())) values.add(permission.trim());
        }
        Collections.sort(values);
        return join(values, ",");
    }

    /** Empty grants on a user/role override must not be confused with "inherit role defaults". */
    static String explicitPermissionCsv(Set<String> permissions) {
        String csv = permissionCsv(permissions);
        return csv.isEmpty() ? EXPLICIT_NO_PERMISSIONS : csv;
    }

    private static String join(List<String> values, String separator) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append(separator);
            out.append(value);
        }
        return out.toString();
    }

    static String canonicalRole(String value) {
        if (value == null) return "user";
        String normalized = value.toLowerCase(Locale.US).replace('ي', 'ی').replace('ك', 'ک')
                .replace('ة', 'ه').replace('\u200c', ' ').trim();
        if (normalized.isEmpty()) return "user";
        String compact = normalized.replaceAll("[\\s_./-]+", "");

        // Roles that receive elevated access must match a known whole role name. Substring
        // matching would turn values such as "assistant manager" or "non-admin" into privileges.
        if (oneOf(compact, "admin", "administrator", "systemadmin", "systemadministrator", "sysadmin",
                "مدیرکل", "مدیرسیستم")) return "admin";
        if (oneOf(compact, "manager", "generalmanager", "salesmanager", "branchmanager", "storemanager",
                "regionalmanager", "مدیر", "modir", "مدیرفروش", "مدیرمجموعه", "مدیربخش", "مدیرشعبه", "مدیرعامل")) return "manager";
        if (oneOf(compact, "senioraccountant", "حسابدارارشد")) return "senior_accountant";
        if (oneOf(compact, "accountant", "حسابدار")) return "accountant";
        if (oneOf(compact, "warehouse", "warehouseoperator", "انباردار", "انبار")) return "warehouse";
        if (oneOf(compact, "collections", "collection", "مطالبات", "وصول")) return "collections";
        if (oneOf(compact, "salesemployee", "sales", "salesperson", "کارمندبخش‌فروش", "کارمندبخش فروش", "کارمندفروش")) return "sales_employee";
        if (oneOf(compact, "distributor", "distribution", "پخش", "مامورپخش", "مامورپخشگر")) return "distributor";
        if (oneOf(compact, "driver", "راننده")) return "driver";
        if (oneOf(compact, "worker", "کارگر")) return "worker";
        if (oneOf(compact, "visitor", "ویزیتور", "بازاریاب")) return "visitor";
        if (oneOf(compact, "senior", "supervisor", "ارشد", "سرپرست")) return "senior";
        if (oneOf(compact, "employee", "کارمند")) return "employee";
        return "user";
    }

    /** Only admin and manager roles use the management-facing shell by default. */
    static boolean isManagementRole(String rawRole) {
        String role = canonicalRole(rawRole);
        return "admin".equals(role) || "manager".equals(role);
    }

    /** A visitor-table identity is a visitor by default; names alone never grant a role. */
    static String fallbackRole(boolean hasAtiranVisitorId) {
        return hasAtiranVisitorId ? "visitor" : "user";
    }

    /** Roles whose customer and sales data must be bounded by an authenticated visitor assignment. */
    static boolean requiresVisitorScope(String rawRole) {
        String role = canonicalRole(rawRole);
        return "visitor".equals(role) || "senior".equals(role) || "sales_employee".equals(role)
                || "distributor".equals(role) || "driver".equals(role);
    }

    /** Shared app shell, role-specific landing page; explicit grants still decide if it can open. */
    static String unifiedHomePage(String rawRole, boolean fullAccess) {
        String role = canonicalRole(rawRole);
        if (fullAccess || "admin".equals(role) || "manager".equals(role)) return "dashboard";
        if ("warehouse".equals(role)) return "warehouse";
        if ("driver".equals(role)) return "staff_delivery";
        if ("accountant".equals(role) || "senior_accountant".equals(role) || "collections".equals(role)) return "reports";
        if ("employee".equals(role) || "worker".equals(role)) return "attendance";
        if ("user".equals(role)) return "settings";
        return "visitor_dashboard";
    }

    /** Resolve route aliases to the permission that actually protects their data. */
    static String permissionForPage(String page) {
        if (page == null || page.trim().isEmpty()) return "";
        String key = page.trim();
        if ("visit".equals(key) || "visitor_more".equals(key)) return "visitor_dashboard";
        if ("store_receipt".equals(key)) return "visitor_receipt";
        if ("health".equals(key)) return "connection_health";
        if ("management".equals(key)) return "management_access";
        if ("manager_more".equals(key)) return "management_tools";
        if ("manager_approvals".equals(key)) return "manager_approvals";
        if ("staff_home".equals(key) || "staff_delivery_detail".equals(key)) return "staff_delivery";
        if (key.startsWith("mgr_")) return "manager_analytics";
        return key;
    }

    /** Small common app controls plus job-specific self-service. */
    static Set<String> defaultPermissions(String rawRole) {
        String role = canonicalRole(rawRole);
        LinkedHashSet<String> p = new LinkedHashSet<>();
        add(p, "settings", "connection_health");

        // Attendance and leave are employee self-service, not a blanket right for every account.
        if (!"user".equals(role) && !"admin".equals(role)) {
            add(p, "attendance", "attendance_self", "leave_balance", "leave_request");
        }

        if ("admin".equals(role)) return Collections.unmodifiableSet(p);

        if ("manager".equals(role)) {
            // Operational oversight by default. User/role grants may add sales, tax, hardware,
            // delivery administration or access management; none is implied by the manager title.
            add(p, "dashboard", "reports", "command", "personnel", "attendance_admin",
                    "manager_approvals", "management_tools", "manager_analytics", "diagnostics", "customers",
                    "customer_detail", "customer_call", "customer_message", "products", "product_detail",
                    "warehouse", "finance", "chat");
        } else if ("senior".equals(role) || "visitor".equals(role) || "sales_employee".equals(role)) {
            add(p, "visitor_dashboard", "visitor_reports", "showcase", "cart", "cart_draft", "cart_submit",
                    "cart_signature", "customer_select", "prefactor_list", "visit_route", "cart_discount",
                    "cart_pdf", "offline_queue", "day_report", "visitor_receipt", "assistant", "customers",
                    "customer_detail", "customer_call", "customer_message", "products", "product_detail");
        } else if ("distributor".equals(role)) {
            add(p, "visitor_dashboard", "visitor_reports", "showcase", "cart", "cart_draft", "customer_select",
                    "prefactor_list", "visit_route", "offline_queue", "day_report", "customers",
                    "customer_detail", "customer_call", "products", "product_detail");
        } else if ("driver".equals(role)) {
            add(p, "staff_delivery");
        } else if ("warehouse".equals(role)) {
            add(p, "warehouse", "products", "product_detail", "showcase");
        } else if ("senior_accountant".equals(role)) {
            add(p, "customers", "customer_detail", "reports", "taxpayers", "tax_settings", "tax_send");
        } else if ("accountant".equals(role)) {
            add(p, "customers", "customer_detail", "reports", "taxpayers");
        } else if ("collections".equals(role)) {
            add(p, "customers", "customer_detail", "customer_call", "customer_message", "reports");
        }
        if ("driver".equals(role) || "employee".equals(role) || "worker".equals(role)) p.add("staff_pay");
        return Collections.unmodifiableSet(p);
    }

    /** Original standalone-flavor defaults; keep them unchanged outside the unified app. */
    static Set<String> legacyDefaultPermissions(String rawRole) {
        String role = canonicalRole(rawRole);
        LinkedHashSet<String> p = new LinkedHashSet<>();
        add(p, "attendance", "attendance_self", "leave_balance", "leave_request");
        if ("admin".equals(role) || "manager".equals(role)) return Collections.unmodifiableSet(p);
        p.add("dashboard");
        if ("senior".equals(role) || "visitor".equals(role) || "sales_employee".equals(role)) {
            add(p, "visitor_dashboard", "showcase", "cart", "cart_draft", "cart_submit", "cart_signature",
                    "customer_select", "prefactor_list", "visit_route", "cart_discount", "cart_pdf",
                    "offline_queue", "day_report", "visitor_receipt", "assistant", "customers", "customer_detail",
                    "customer_call", "customer_message", "products", "product_detail");
        } else if ("distributor".equals(role)) {
            add(p, "visitor_dashboard", "showcase", "cart", "cart_draft", "customer_select",
                    "prefactor_list", "visit_route", "offline_queue", "day_report", "customers",
                    "customer_detail", "customer_call", "products", "product_detail");
        } else if ("driver".equals(role)) {
            add(p, "visitor_dashboard", "customers", "customer_call");
        } else if ("worker".equals(role)) {
            p.add("products");
        } else if ("warehouse".equals(role)) {
            add(p, "warehouse", "products", "product_detail", "showcase");
        } else if ("senior_accountant".equals(role)) {
            add(p, "customers", "customer_detail", "reports", "command", "taxpayers", "tax_send", "connection_health");
        } else if ("accountant".equals(role)) {
            add(p, "customers", "customer_detail", "reports", "taxpayers");
        } else if ("employee".equals(role)) {
            add(p, "customers", "products");
        } else if ("collections".equals(role)) {
            add(p, "customers", "customer_detail", "customer_call", "customer_message", "reports");
        }
        return Collections.unmodifiableSet(p);
    }

    /** Detects the old all-permissions manager profile so the unified app can safely rebase it. */
    static boolean hasLegacyFullManagerGrants(Set<String> permissions) {
        return permissions != null && permissions.containsAll(LEGACY_FULL_MANAGER_PERMISSIONS);
    }

    static Set<String> legacyFullManagerPermissions() {
        return LEGACY_FULL_MANAGER_PERMISSIONS;
    }

    static boolean allows(String rawRole, Set<String> permissions, String permission) {
        String role = canonicalRole(rawRole);
        // The system administrator is the only unconditional superuser. A manager receives a
        // role-specific profile; explicit user/role grants are honored exactly as stored.
        if ("admin".equals(role)) return true;
        if (permission == null || permission.trim().isEmpty()) return true;
        Set<String> grants = permissions == null ? Collections.emptySet() : permissions;
        return grants.contains(permission.trim());
    }

    private static Set<String> legacyManagerPermissions() {
        LinkedHashSet<String> permissions = new LinkedHashSet<>();
        add(permissions, "dashboard", "visitor_dashboard", "showcase", "cart", "cart_draft", "cart_submit",
                "visitor_receipt", "cart_signature", "customer_select", "prefactor_list", "visit_route",
                "cart_discount", "cart_pdf", "offline_queue", "day_report", "customers", "customer_detail",
                "customer_call", "customer_message", "products", "product_detail", "attendance",
                "attendance_self", "leave_balance", "leave_request", "attendance_admin", "personnel",
                "reports", "command", "assistant", "ai_settings", "chat", "taxpayers", "tax_settings",
                "tax_send", "cameras", "alarm", "hardware_control", "settings", "connection_health",
                "management_access", "production");
        return Collections.unmodifiableSet(permissions);
    }

    private static boolean oneOf(String value, String... accepted) {
        for (String candidate : accepted) {
            String normalized = candidate.toLowerCase(Locale.US).replace('ي', 'ی').replace('ك', 'ک')
                    .replace('ة', 'ه').replace('\u200c', ' ').trim().replaceAll("[\\s_./-]+", "");
            if (normalized.equals(value)) return true;
        }
        return false;
    }

    private static void add(Set<String> values, String... items) {
        Collections.addAll(values, items);
    }
}
