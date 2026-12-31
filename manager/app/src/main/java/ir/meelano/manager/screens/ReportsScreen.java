package ir.meelano.manager.screens;

import ir.meelano.manager.core.Diag;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import ir.meelano.manager.core.CacheStore;
import ir.meelano.manager.core.AtiranSpecialReports;

import ir.meelano.manager.MainActivity;
import ir.meelano.manager.R;
import ir.meelano.manager.core.Filter;
import ir.meelano.manager.core.ExitPermitQueries;
import ir.meelano.manager.core.ExitPermitEvidence;
import ir.meelano.manager.core.HomeNumberFormatter;
import ir.meelano.manager.core.Jalali;
import ir.meelano.manager.core.Money;
import ir.meelano.manager.core.Queries;
import ir.meelano.manager.core.ReportCatalog;
import ir.meelano.manager.core.VisitorScorecard;
import ir.meelano.manager.core.RoleStore;
import ir.meelano.manager.core.AtiranAuth;
import ir.meelano.manager.data.Meta;
import ir.meelano.manager.data.Repo;
import ir.meelano.manager.data.Row;
import ir.meelano.manager.ui.Charts;
import ir.meelano.manager.ui.FilterSheet;
import ir.meelano.manager.ui.Kit;
import ir.meelano.manager.ui.Theme;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Reports center: 52 management reports, search, category landing, charts, tables and export. */
public class ReportsScreen extends Screen {
    private final Filter filter = new Filter();
    private ReportCatalog.Spec sel;
    /** Set by the command room to open one report group directly. */
    public static String pendingCategory = null;
    private String selCat;
    /** Browse search is separate from the report's date/status filter. */
    private String browseQuery = "";
    private LinearLayout contentRef;
    private long exitPermitReadAtMillis;
    private String exitPermitBusinessDate = Jalali.todayStr();
    private String exitPermitQueueFilter = ExitPermitEvidence.FILTER_ALL;

    private static final ReportCatalog.Col[] EXIT_PERMIT_INVOICE_COLS = {
            new ReportCatalog.Col("invoiceNo", "شماره فاکتور", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("invoiceDate", "تاریخ فاکتور", ReportCatalog.T_DATE),
            new ReportCatalog.Col("visitor", "ویزیتور • sailfact.vis_rdf", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("allAmount", "sailfact.all", ReportCatalog.T_MONEY),
            new ReportCatalog.Col("allFelAmount", "sailfact.all_fel", ReportCatalog.T_MONEY),
            new ReportCatalog.Col("allDelta", "اختلاف all−all_fel", ReportCatalog.T_MONEY),
            new ReportCatalog.Col("plannedDistributor", "موزع مجوز • taraz.mamorp_name", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("plannedDistributorId", "شناسهٔ موزع مجوز", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("confirmedDistributor", "موزع ثبت‌شده • TaeediehErsalFactor", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("confirmedDistributorId", "شناسهٔ موزع ثبت‌شده", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("deliveryStatus", "وضعیت ثبت تأیید تحویل", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("deliveryReason", "دلیل/منبع وضعیت", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("distributorComparison", "مقایسهٔ موزع", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("invoiceStatusRaw", "مقدار خام sailfact.Status • بدون تفسیر", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("invoiceStatusAvailable", "دسترس‌پذیری ستون Status", ReportCatalog.T_TEXT),
            new ReportCatalog.Col("permitDataConflict", "تعارض دادهٔ taraz (۱=بله)", ReportCatalog.T_NUM)
    };

    public ReportsScreen(MainActivity a) {
        super(a);
    }

    @Override
    public String id() { return "reports"; }

    @Override
    public String title() { return "گزارشات"; }

    @Override
    public String glyph() { return Theme.isLight() ? "▤" : "📊"; }

    @Override
    public int accent() { return Theme.GOLD; }

    @Override
    public String heroArtworkId() {
        if (sel != null) return "report_" + sel.id;
        if (selCat == null) return id();
        if (ReportCatalog.TREASURY.equals(selCat)) return "report_group_treasury";
        for (ReportCatalog.Spec spec : ReportCatalog.ALL)
            if (selCat.equals(spec.section)) return "report_group_" + spec.id;
        return id();
    }

    private View reportHero(String glyph, String title, String subtitle, int accent) {
        return a.kit.hero(glyph, title, subtitle, accent, heroArtworkId());
    }

    @Override
    public Filter filter() { return filter; }

    @Override
    public FilterSheet.Config filterConfig() {
        if (sel == null) return null;
        boolean search = "fleeing_customers".equals(sel.id) || "lost_basket".equals(sel.id)
                || "cheque_reliability".equals(sel.id) || "stock_forecast".equals(sel.id)
                || "dying_stock".equals(sel.id) || "fresh_debtors".equals(sel.id)
                || "order_suggest".equals(sel.id) || "invoice_profit".equals(sel.id)
                || "visitor_scorecard".equals(sel.id) || "expiry_watch".equals(sel.id)
                || "staff_attendance".equals(sel.id) || sel.id.startsWith("sf_");
        if (!sel.needsRange && !search) return null;
        FilterSheet.Config c = new FilterSheet.Config();
        c.search = search;
        c.searchHint = "visitor_scorecard".equals(sel.id) ? "جستجوی نام ویزیتور…"
                : ("expiry_watch".equals(sel.id) ? "جستجوی نام یا کد کالا…"
                : ("staff_attendance".equals(sel.id) ? "جستجوی نام یا شناسه پرسنل…" : "جستجوی مشتری / کالا / فاکتور…"));
        c.visitors = "visitor_scorecard".equals(sel.id);
        c.range = sel.needsRange;
        return c;
    }

    @Override
    public boolean onBack() {
        if (sel == null && selCat == null) return false;
        if (sel != null) sel = null;
        else selCat = null;
        a.refreshChrome();
        if (contentRef != null) render(contentRef);
        return true;
    }

    private int sectionAccent(String section) {
        return accentForSection(section, Theme.isLight());
    }

    /** Stable, high-contrast hues keep every report family recognizable in all Manager skins. */
    static int accentForSection(String section, boolean light) {
        if ("ویژه مدیر".equals(section)) return light ? 0xFF805B18 : 0xFFE4C06D;
        if ("فروش".equals(section)) return light ? 0xFFA94F00 : 0xFFFFAA70;
        if ("مشتریان".equals(section)) return light ? 0xFF176B45 : 0xFF67D59D;
        if ("تحلیل ویزیتور و مسیر".equals(section)) return light ? 0xFF355D94 : 0xFF8CB9FF;
        if ("خرید".equals(section)) return light ? 0xFF9B2F5B : 0xFFFF9BC1;
        if ("دریافتی‌ها و پرداخت".equals(section)) return light ? 0xFF1C6B63 : 0xFF73D4C2;
        if ("چک‌ها".equals(section)) return light ? 0xFF674AA6 : 0xFFBBA8FF;
        if ("عملکرد صندوق".equals(section)) return light ? 0xFF166C53 : 0xFF89D4A3;
        if ("بانک و صندوق".equals(section)) return light ? 0xFF2C5878 : 0xFF90BCEB;
        if ("خزانه‌داری".equals(section)) return light ? 0xFF5B4B87 : 0xFFC6B1F0;
        if ("کالا و انبار".equals(section)) return light ? 0xFF536F24 : 0xFFB9D982;
        if ("سرفصل‌ها".equals(section)) return light ? 0xFF405E85 : 0xFF9EB7DB;
        if ("سود و زیان".equals(section)) return light ? 0xFF8A4A12 : 0xFFF3C27A;
        if ("هزینه‌ها".equals(section)) return light ? 0xFF9F3451 : 0xFFFF99AF;
        if ("پرسنل و نظارت".equals(section)) return light ? 0xFF4F5E70 : 0xFFAAB8C8;
        if ("برگشتی و ابطالی".equals(section)) return light ? 0xFFB3261E : 0xFFFF8179;
        if ("هوشمند".equals(section)) return light ? 0xFF087E8B : 0xFF61D0DA;
        if ("گزارش‌های اختصاصی".equals(section)) return light ? 0xFF693F8F : 0xFFC9A7F1;
        return light ? 0xFF667085 : 0xFF9AA3B5;
    }

    private int sectionIcon(String section) {
        if ("ویژه مدیر".equals(section)) return R.drawable.mi_military_tech;
        if ("فروش".equals(section)) return R.drawable.mi_point_of_sale;
        if ("خرید".equals(section)) return R.drawable.mi_shopping_cart;
        if ("دریافتی‌ها و پرداخت".equals(section)) return R.drawable.mi_payments;
        if ("چک‌ها".equals(section)) return R.drawable.mi_cheque;
        if ("عملکرد صندوق".equals(section)) return R.drawable.mi_account_balance_wallet;
        if ("خزانه‌داری".equals(section)) return R.drawable.mi_account_balance;
        if ("کالا و انبار".equals(section)) return R.drawable.mi_inventory_2;
        if ("مشتریان".equals(section)) return R.drawable.mi_group;
        if ("ویزیتورها".equals(section)) return R.drawable.mi_directions_car;
        if ("سود و زیان".equals(section)) return R.drawable.mi_profit;
        if ("بانک و صندوق".equals(section)) return R.drawable.mi_account_balance;
        if ("پرسنل و نظارت".equals(section)) return R.drawable.mi_admin_panel_settings;
        if ("هوشمند".equals(section)) return R.drawable.mi_lightbulb;
        if ("هزینه‌ها".equals(section)) return R.drawable.mi_trending_down;
        if ("برگشتی و ابطالی".equals(section)) return R.drawable.mi_assignment_return;
        if ("تحلیل ویزیتور و مسیر".equals(section)) return R.drawable.mi_bar_chart;
        if ("سرفصل‌ها".equals(section)) return R.drawable.mi_account_balance;
        return R.drawable.mi_widgets;
    }

    @Override
    public void render(final LinearLayout content) {
        contentRef = content;
        if (!restored) {
            restored = true;
            restoreState();
        }
        if (pendingCategory != null) {
            selCat = pendingCategory;
            sel = null;
            pendingCategory = null;
        }
        String role = reportRole();
        if (sel != null && !ReportCatalog.availableToRole(sel, role)) sel = null;
        if (selCat != null && !hasVisibleSection(selCat, role)) selCat = null;
        if (sel == null) renderList(content);
        else renderReport(content, sel);
        saveState();
    }

    private static final String STATE_PREFS = "reports_state";
    private boolean restored = false;

    private String reportRole() {
        String role = AtiranAuth.sessionRole(a);
        if (role != null && !role.isEmpty()) return role;
        return RoleStore.enabled(a) ? RoleStore.current(a) : RoleStore.ADMIN;
    }

    private List<ReportCatalog.Spec> visibleReports() {
        List<ReportCatalog.Spec> out = new ArrayList<>();
        String role = reportRole();
        for (ReportCatalog.Spec spec : ReportCatalog.ALL)
            if (ReportCatalog.availableToRole(spec, role)) out.add(spec);
        return out;
    }

    private boolean hasVisibleSection(String section, String role) {
        for (ReportCatalog.Spec spec : ReportCatalog.ALL)
            if (section.equals(spec.section) && ReportCatalog.availableToRole(spec, role)) return true;
        if (ReportCatalog.TREASURY.equals(section)) {
            for (ReportCatalog.Spec spec : ReportCatalog.ALL)
                if (ReportCatalog.isTreasurySection(spec.section)
                        && ReportCatalog.availableToRole(spec, role)) return true;
        }
        return false;
    }

    /** Restores the last section, report, period and search so returning to Reports picks up where the user left off. */
    private void restoreState() {
        try {
            android.content.SharedPreferences p = a.getSharedPreferences(STATE_PREFS, android.content.Context.MODE_PRIVATE);
            String rep = p.getString("rep", "");
            String cat = p.getString("cat", "");
            if (!rep.isEmpty()) sel = ReportCatalog.byId(rep);
            if (sel == null && !cat.isEmpty()) selCat = cat;
            int preset = p.getInt("preset", -1);
            if (preset >= 0) filter.preset = preset;
            filter.from = p.getString("from", filter.from);
            filter.to = p.getString("to", filter.to);
            filter.search = p.getString("search", filter.search);
        } catch (Exception ignored) {
            Diag.ignored("ReportsScreen:restore", ignored);
        }
    }

    private void saveState() {
        try {
            a.getSharedPreferences(STATE_PREFS, android.content.Context.MODE_PRIVATE).edit()
                    .putString("rep", sel == null ? "" : sel.id)
                    .putString("cat", selCat == null ? "" : selCat)
                    .putInt("preset", filter.preset)
                    .putString("from", filter.from == null ? "" : filter.from)
                    .putString("to", filter.to == null ? "" : filter.to)
                    .putString("search", filter.search == null ? "" : filter.search)
                    .apply();
        } catch (Exception ignored) {
            Diag.ignored("ReportsScreen:save", ignored);
        }
    }

    private void renderList(final LinearLayout content) {
        content.removeAllViews();
        content.addView(reportHero(glyph(), title(),
                Money.fa(String.valueOf(visibleReports().size())) + " گزارش در دسترس این نقش • جست‌وجوی سریع و دسته‌بندی‌شده",
                accent()), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
        if (RoleStore.allowed(a, "analytics"))
            content.addView(a.kit.btnIllustrated("داشبورد تحلیلی فروش", "analytics",
                    v -> a.nav("analytics")), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
        LinearLayout tr = a.kit.h();
        tr.addView(a.kit.btnIllustrated("فاکتورهای فروش", "sales", v -> a.nav("sales")), a.kit.wlp(1f));
        if (RoleStore.allowed(a, "buy")) {
            tr.addView(a.kit.space(8));
            tr.addView(a.kit.btnIllustrated("فاکتورهای خرید", "purchase", v -> a.nav("buy")), a.kit.wlp(1f));
        }
        content.addView(tr, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
        content.addView(a.kit.searchBar("جست‌وجوی نام، کاربرد یا دستهٔ گزارش…", browseQuery, q -> {
            browseQuery = q == null ? "" : q.trim();
            selCat = null;
            render(contentRef);
        }), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));

        if (!normalize(browseQuery).isEmpty()) {
            List<ReportCatalog.Spec> results = filteredReports(browseQuery, null);
            content.addView(a.kit.sectionHead("نتایج جست‌وجو",
                    Money.fa(String.valueOf(results.size())) + " گزارش", null), a.kit.lp(-1, -2));
            content.addView(a.kit.gap(6));
            if (results.isEmpty()) {
                content.addView(a.kit.empty("گزارشی با این عبارت پیدا نشد",
                        "نام گزارش، دسته یا کاربرد آن را کوتاه‌تر جست‌وجو کنید."), a.kit.lp(-1, -2));
                return;
            }
            addReportRows(content, results);
            return;
        }

        if (selCat == null) {
            java.util.List<String> secs = new java.util.ArrayList<>();
            java.util.List<Integer> counts = new java.util.ArrayList<>();
            for (ReportCatalog.Spec spec : visibleReports()) {
                if (ReportCatalog.isTreasurySection(spec.section)) {
                    // All treasury sub-sections live behind one «خزانه‌داری» card.
                    if (!secs.contains(ReportCatalog.TREASURY)) { secs.add(ReportCatalog.TREASURY); counts.add(0); }
                    int tx = secs.indexOf(ReportCatalog.TREASURY);
                    counts.set(tx, counts.get(tx) + 1);
                    continue;
                }
                int ix = secs.indexOf(spec.section);
                if (ix < 0) {
                    secs.add(spec.section);
                    counts.add(1);
                } else counts.set(ix, counts.get(ix) + 1);
            }
            sortSectionsByPriority(secs, counts);
            int cols = a.kit.isWide() ? 3 : 2;
            LinearLayout grid = a.kit.v();
            LinearLayout row = null;
            for (int i = 0; i < secs.size(); i++) {
                if (i % cols == 0) {
                    row = a.kit.h();
                    LinearLayout.LayoutParams rp = a.kit.lp(-1, -2);
                    if (i > 0) rp.setMargins(0, Theme.dp(10), 0, 0);
                    grid.addView(row, rp);
                } else {
                    row.addView(a.kit.space(10));
                }
                row.addView(catCard(secs.get(i), counts.get(i)), a.kit.wlp(1f));
            }
            if (secs.size() % cols != 0 && row != null)
                row.addView(a.kit.space(10), a.kit.wlp(1f));
            content.addView(grid, a.kit.lp(-1, -2));
            return;
        }

        if (ReportCatalog.TREASURY.equals(selCat)) {
            // The treasury group: its sub-sections, each opening its own report list.
            content.addView(a.kit.btnGhost("‹ همه دسته‌ها", Theme.GOLD, v -> {
                selCat = null;
                render(contentRef);
            }), a.kit.lp(-1, -2));
            content.addView(a.kit.gap(10));
            int treasuryTotal = 0;
            for (ReportCatalog.Spec spec : visibleReports())
                if (ReportCatalog.isTreasurySection(spec.section)) treasuryTotal++;
            content.addView(reportHero("▤", ReportCatalog.TREASURY,
                    "بخش‌های مالی و بانکی • " + Money.fa(String.valueOf(treasuryTotal)) + " گزارش",
                    sectionAccent(selCat)), a.kit.lp(-1, -2));
            content.addView(a.kit.gap(12));
            java.util.List<String> subs = new java.util.ArrayList<>();
            java.util.List<Integer> subCounts = new java.util.ArrayList<>();
            for (ReportCatalog.Spec spec : visibleReports()) {
                if (!ReportCatalog.isTreasurySection(spec.section)) continue;
                int ix = subs.indexOf(spec.section);
                if (ix < 0) { subs.add(spec.section); subCounts.add(1); }
                else subCounts.set(ix, subCounts.get(ix) + 1);
            }
            for (int i = 0; i < subs.size(); i++) {
                if (i > 0) content.addView(a.kit.gap(8));
                content.addView(treasurySectionRow(subs.get(i), subCounts.get(i)), a.kit.lp(-1, -2));
            }
            return;
        }

        final boolean inTreasury = ReportCatalog.isTreasurySection(selCat);
        content.addView(a.kit.btnGhost(inTreasury ? "‹ " + ReportCatalog.TREASURY : "‹ همه دسته‌ها", Theme.GOLD, v -> {
            selCat = inTreasury ? ReportCatalog.TREASURY : null;
            render(contentRef);
        }), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
        content.addView(reportHero("▤", selCat,
                "گزارش‌های این دسته • " + Money.fa(String.valueOf(countInSection(selCat))) + " مورد",
                sectionAccent(selCat)), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(12));
        addReportRows(content, filteredReports("", selCat));
    }

    /** Stable manager order: action, customers and field team, supply, then finance and controls. */
    private static final String[] SECTION_PRIORITY = {"ویژه مدیر", "فروش", "مشتریان",
            "تحلیل ویزیتور و مسیر", "خرید", ReportCatalog.TREASURY, "کالا و انبار",
            "سود و زیان", "برگشتی و ابطالی", "هوشمند", "پرسنل و نظارت",
            "گزارش‌های اختصاصی"};

    private static void sortSectionsByPriority(List<String> sections, List<Integer> counts) {
        for (int i = 0; i < sections.size(); i++) {
            for (int j = i + 1; j < sections.size(); j++) {
                if (sectionPriority(sections.get(j), SECTION_PRIORITY)
                        < sectionPriority(sections.get(i), SECTION_PRIORITY)) {
                    String section = sections.get(i);
                    sections.set(i, sections.get(j));
                    sections.set(j, section);
                    Integer count = counts.get(i);
                    counts.set(i, counts.get(j));
                    counts.set(j, count);
                }
            }
        }
    }

    private static int sectionPriority(String section, String[] priority) {
        for (int i = 0; i < priority.length; i++) if (priority[i].equals(section)) return i;
        return priority.length;
    }

    private int countInSection(String section) {
        int n = 0;
        for (ReportCatalog.Spec spec : visibleReports())
            if (section.equals(spec.section)) n++;
        return n;
    }

    private List<ReportCatalog.Spec> filteredReports(String query, String section) {
        List<ReportCatalog.Spec> out = new ArrayList<>();
        String q = normalize(query);
        for (ReportCatalog.Spec spec : visibleReports()) {
            if (section != null && !section.equals(spec.section)) continue;
            if (!q.isEmpty() && !normalize(spec.title + " " + spec.desc + " " + spec.section + " " + spec.id).contains(q))
                continue;
            out.add(spec);
        }
        // Search across the catalog follows the same manager-first category order as the landing page.
        if (section == null && out.size() > 1) {
            java.util.Collections.sort(out, (left, right) -> Integer.compare(
                    reportSectionPriority(left.section), reportSectionPriority(right.section)));
        }
        return out;
    }

    private static int reportSectionPriority(String section) {
        return sectionPriority(ReportCatalog.isTreasurySection(section) ? ReportCatalog.TREASURY : section,
                SECTION_PRIORITY);
    }

    private void addReportRows(LinearLayout content, List<ReportCatalog.Spec> rows) {
        for (final ReportCatalog.Spec spec : rows) {
            View r = reportRow(spec);
            LinearLayout.LayoutParams p = a.kit.lp(-1, -2);
            p.setMargins(0, 0, 0, Theme.dp(9));
            content.addView(r, p);
        }
    }

    /** Search and category browse use the same Persian-aware normalization. */
    private static String normalize(String s) {
        if (s == null) return "";
        return s.replace('ي', 'ی').replace('ك', 'ک').replace("\u200c", "")
                .toLowerCase(java.util.Locale.ROOT).trim();
    }

    private View reportRow(final ReportCatalog.Spec spec) {
        final int color = sectionAccent(spec.section);
        LinearLayout c = a.kit.h();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Theme.card());
        c.setPadding(Theme.dp(12), Theme.dp(11), Theme.dp(12), Theme.dp(11));
        Theme.lift(c, Theme.cardElevation());

        int reportVector = reportIcon(spec);
        FrameLayout iconBadge = new FrameLayout(a);
        iconBadge.setBackground(Theme.avatar(Theme.alpha(color, Theme.isLight() ? 22 : 28)));
        ImageView icon = a.kit.icon(reportVector, color, 22);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                Theme.dp(24), Theme.dp(24), Gravity.CENTER);
        iconBadge.addView(icon, iconLp);
        c.addView(iconBadge, new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        c.addView(a.kit.space(10));

        LinearLayout copy = a.kit.v();
        TextView title = a.kit.text(spec.title, 13.5f, Theme.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(title, a.kit.lp(-1, -2));
        String meta = spec.section + " • " + (spec.needsRange ? "بازه‌دار" : "گزارش کلی");
        TextView detail = a.kit.text(meta + " • " + spec.desc, 10.5f, Theme.MUTED, false);
        detail.setMaxLines(2);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(detail, a.kit.lp(-1, -2));
        c.addView(copy, a.kit.wlp(1f));
        c.addView(a.kit.space(6));

        ImageView arrow = new ImageView(a);
        arrow.setImageResource(R.drawable.mi_chevron_left);
        arrow.setColorFilter(Theme.MUTED);
        arrow.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        c.addView(arrow, new LinearLayout.LayoutParams(Theme.dp(24), Theme.dp(40)));
        c.setContentDescription(spec.title + "؛ " + spec.section + "؛ بازه‌دار: "
                + (spec.needsRange ? "بله" : "خیر") + "؛ باز کردن گزارش");
        Theme.pressable(c);
        c.setOnClickListener(v -> {
            sel = spec;
            a.refreshChrome();
            render(contentRef);
        });
        return c;
    }

    /** One purpose-matched vector icon for each report entry. */
    private int reportIcon(ReportCatalog.Spec spec) {
        switch (spec.id) {
            case "today_top": return R.drawable.mi_point_of_sale;
            case "cheques_today": return R.drawable.mi_schedule;
            case "dying_stock": return R.drawable.mi_hourglass_top;
            case "fresh_debtors": return R.drawable.mi_person_search;
            case "fleeing_customers": return R.drawable.mi_directions_car;
            case "lost_basket": return R.drawable.mi_shopping_bag;
            case "cheque_reliability": return R.drawable.mi_verified_user;
            case "visitor_yield": return R.drawable.mi_badge;
            case "visitor_scorecard": return R.drawable.mi_badge;
            case "expiry_watch": return R.drawable.mi_hourglass_top;
            case "staff_attendance": return R.drawable.mi_schedule;
            case "golden_hours": return R.drawable.mi_bolt;
            case "sleeping_capital": return R.drawable.mi_account_balance_wallet;
            case "stock_forecast": return R.drawable.mi_trending_down;
            case "order_suggest": return R.drawable.mi_add_shopping_cart;
            case "invoice_profit": return R.drawable.mi_request_quote;
            case "exit_permit_daily": return R.drawable.mi_local_shipping;
            case "sales_daily": return R.drawable.mi_calendar_month;
            case "sales_top_products": return R.drawable.mi_star_fill;
            case "sales_by_customer": return R.drawable.mi_group;
            case "sales_monthly": return R.drawable.mi_event;
            case "yoy_sales": return R.drawable.mi_compare_arrows;
            case "sales_by_visitor": return R.drawable.mi_directions_car;
            case "sales_by_route": return R.drawable.mi_location_on;
            case "sales_by_group": return R.drawable.mi_category;
            case "unsettled": return R.drawable.mi_assignment_late;
            case "aging": return R.drawable.mi_history;
            case "buy_daily": return R.drawable.mi_shopping_cart;
            case "buy_top_products": return R.drawable.mi_shopping_cart_fill;
            case "buy_monthly": return R.drawable.mi_work_history;
            case "buy_by_party": return R.drawable.mi_storefront;
            case "in_daily": return R.drawable.mi_download;
            case "out_daily": return R.drawable.mi_upload;
            case "pos_by_bank": return R.drawable.mi_credit_card;
            case "cheque_due_in": return R.drawable.mi_schedule;
            case "cheque_due_out": return R.drawable.mi_timer;
            case "cheque_bounced_in": return R.drawable.mi_error;
            case "out_of_stock": return R.drawable.mi_block;
            case "low_stock": return R.drawable.mi_warning;
            case "stock_value": return R.drawable.mi_inventory_2;
            case "debtors": return R.drawable.mi_person_search;
            case "creditors": return R.drawable.mi_account_balance_wallet;
            case "new_customers": return R.drawable.mi_person;
            case "inactive_customers": return R.drawable.mi_visibility_off;
            case "visitor_perf": return R.drawable.mi_directions_car;
            case "users": return R.drawable.mi_admin_panel_settings;
            case "changes": return R.drawable.mi_history;
            case "profit_daily": return R.drawable.mi_trending_up;
            case "profit_by_product": return R.drawable.mi_sell;
            case "profit_by_customer": return R.drawable.mi_group;
            case "low_margin_products": return R.drawable.mi_trending_down;
            case "profit_costs": return R.drawable.mi_trending_down;
            case "sales_notconfirmed": return R.drawable.mi_pending;
            case "buy_notconfirmed": return R.drawable.mi_assignment_late;
            case "returns_by_kind": return R.drawable.mi_assignment_return;
            case "returns_list": return R.drawable.mi_receipt_long;
            case "bank_turnover": return R.drawable.mi_account_balance;
            case "cows": return R.drawable.mi_store;
            default: return sectionIcon(spec.section);
        }
    }

    private View catCard(final String section, int count) {
        final int color = sectionAccent(section);
        LinearLayout c = a.kit.card(color);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setMinimumHeight(Theme.dp(142));
        c.setPadding(Theme.dp(11), Theme.dp(12), Theme.dp(11), Theme.dp(12));
        FrameLayout badge = new FrameLayout(a);
        badge.setBackground(Theme.avatar(Theme.alpha(color, Theme.isLight() ? 34 : 42)));
        ImageView iv = new ImageView(a);
        try {
            int art = Theme.icon3d(sectionIcon(section));
            iv.setImageResource(art);
            if (Theme.isIcon3d(art)) iv.clearColorFilter();
            else iv.setColorFilter(color);
        } catch (Exception ignored) { Diag.ignored("ReportsScreen:categoryArt", ignored); }
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(iv, new FrameLayout.LayoutParams(Theme.dp(38), Theme.dp(38), Gravity.CENTER));
        c.addView(badge, new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        c.addView(a.kit.gap(7));

        TextView title = a.kit.text(section, 13.5f, color, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(title, a.kit.lp(-1, -2));
        c.addView(a.kit.gap(5));

        TextView countBadge = a.kit.text(Money.fa(String.valueOf(count)) + " گزارش",
                10.5f, color, true);
        countBadge.setGravity(Gravity.CENTER);
        countBadge.setSingleLine(true);
        countBadge.setPadding(Theme.dp(9), Theme.dp(3), Theme.dp(9), Theme.dp(3));
        countBadge.setBackground(Theme.pill(color));
        c.addView(countBadge, a.kit.lp(-2, -2));
        c.setContentDescription(section + "؛ " + Money.fa(String.valueOf(count)) + " گزارش");
        Theme.pressable(c);
        c.setOnClickListener(v -> {
            selCat = section;
            render(contentRef);
        });
        return c;
    }

    /** Full-width treasury subcategories use a concise, color-coded row instead of oversized tiles. */
    private View treasurySectionRow(final String section, int count) {
        final int color = sectionAccent(section);
        LinearLayout row = a.kit.h();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(12), Theme.dp(10), Theme.dp(12), Theme.dp(10));
        row.setBackground(Theme.cardAccent(color));
        Theme.lift(row, Theme.cardElevation());

        FrameLayout badge = new FrameLayout(a);
        badge.setBackground(Theme.avatar(Theme.alpha(color, Theme.isLight() ? 30 : 38)));
        badge.addView(a.kit.icon(sectionIcon(section), color, 21),
                new FrameLayout.LayoutParams(Theme.dp(23), Theme.dp(23), Gravity.CENTER));
        row.addView(badge, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
        row.addView(a.kit.space(10));

        TextView title = a.kit.text(section, 13.5f, color, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(title, a.kit.wlp(1f));
        row.addView(a.kit.space(8));

        TextView countBadge = a.kit.text(Money.fa(String.valueOf(count)) + " گزارش",
                10.5f, color, true);
        countBadge.setGravity(Gravity.CENTER);
        countBadge.setSingleLine(true);
        countBadge.setPadding(Theme.dp(9), Theme.dp(5), Theme.dp(9), Theme.dp(5));
        countBadge.setBackground(Theme.pill(color));
        row.addView(countBadge, a.kit.lp(-2, -2));
        row.addView(a.kit.space(6));

        ImageView arrow = new ImageView(a);
        arrow.setImageResource(R.drawable.mi_chevron_left);
        arrow.setColorFilter(color);
        arrow.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        row.addView(arrow, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(38)));
        row.setContentDescription(section + "؛ " + Money.fa(String.valueOf(count)) + " گزارش؛ باز کردن بخش");
        Theme.pressable(row);
        row.setOnClickListener(v -> {
            selCat = section;
            render(contentRef);
        });
        return row;
    }

    private static boolean isExitPermitDaily(String id) {
        return "exit_permit_daily".equals(id);
    }

    /** Subtitle/export period for reports whose date is fixed by their data source. */
    private String reportSubtitle(ReportCatalog.Spec spec) {
        if (isExitPermitDaily(spec.id)) {
            String readAt = exitPermitReadAtMillis > 0
                    ? HomeNumberFormatter.dateTime(exitPermitReadAtMillis) : "هنوز خوانش زنده انجام نشده";
            return "روز کاری " + Money.fa(exitPermitBusinessDate) + " از taraz.date__"
                    + " • دریافت روی دستگاه: " + readAt
                    + " • مبالغ: sailfact.all / all_fel؛ ذخیرهٔ ریال؛ نمایش " + Money.unitName();
        }
        return spec.needsRange ? filter.rangeFa() : spec.desc;
    }

    /** In-content filter bar under the report hero (v12: filters live inside each report). */
    private void filterBarInto(LinearLayout content, ReportCatalog.Spec spec) {
        if (!spec.needsRange || filter() == null) return;
        Filter f = filter();
        content.addView(a.kit.filterBar(f.describeFa(), !f.isDefault(), v -> a.openFilter()), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
    }

    private void renderReport(final LinearLayout content, final ReportCatalog.Spec spec) {
        // Returns open on «امروز» (daily) instead of the generic 30-day window.
        if (("returns_by_kind".equals(spec.id) || "returns_list".equals(spec.id))
                && filter.preset == Filter.P_LAST30) {
            filter.defaultPreset = Filter.P_TODAY;
            filter.preset = Filter.P_TODAY;
            filter.applyPreset();
        }
        content.removeAllViews();
        content.addView(a.kit.btnGhost("‹ بازگشت به فهرست", Theme.GOLD, v -> onBack()), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
        content.addView(reportHero("▤", spec.title, reportSubtitle(spec), sectionAccent(spec.section)), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
        filterBarInto(content, spec);
        content.addView(a.kit.gap(12));
        content.addView(a.kit.loading("در حال تهیه گزارش…"), a.kit.lp(-1, -2));
        final Filter f = filter.copy();
        final String permitBusinessDate = isExitPermitDaily(spec.id) ? Jalali.todayStr() : "";
        if (isExitPermitDaily(spec.id)) {
            exitPermitBusinessDate = permitBusinessDate;
            exitPermitReadAtMillis = 0L;
        }
        // Offline copy is keyed by the range and search, so a cached report never shows another period.
        final String cacheKey = cacheKey(spec.id, f);
        final Repo.Cb<List<Row>> cb = new Repo.Cb<List<Row>>() {
            @Override
            public void ok(List<Row> rows) {
                if (isExitPermitDaily(spec.id)) exitPermitReadAtMillis = System.currentTimeMillis();
                if (!isExitPermitDaily(spec.id)) {
                    java.util.Map<String, Object> sm = new java.util.LinkedHashMap<>();
                    sm.put("rows", rows);
                    CacheStore.saveData(a, cacheKey, cacheNow(), sm);
                }
                buildReport(content, spec, rows);
            }

            @Override
            public void fail(String faError) {
                if (isExitPermitDaily(spec.id)) exitPermitReadAtMillis = 0L;
                if (!isExitPermitDaily(spec.id)) {
                    String[] lab = {""};
                    java.util.Map<String, Object> cm = CacheStore.loadData(a, cacheKey, lab);
                    if (cm != null) {
                        buildReport(content, spec, CacheStore.rows(cm, "rows"));
                        offlineBanner(content, lab[0], faError);
                        return;
                    }
                }
                content.removeAllViews();
                content.addView(a.kit.btnGhost("‹ بازگشت به فهرست", Theme.GOLD, v -> onBack()), a.kit.lp(-1, -2));
                content.addView(a.kit.gap(10));
                content.addView(reportHero("▤", spec.title, reportSubtitle(spec), sectionAccent(spec.section)), a.kit.lp(-1, -2));
                content.addView(a.kit.gap(8));
                filterBarInto(content, spec);
                content.addView(a.kit.gap(12));
                String msg = faError == null || faError.isEmpty() ? "گزارش قابل تهیه نیست" : faError;
                if (isExitPermitDaily(spec.id) && a.settings.offlineMode())
                    msg = "برای دیدن عدد جاری امروز باید گزارش آنلاین از دیتابیس آتیران اجرا شود؛ نسخهٔ آفلاینِ شبانه نمایش داده نمی‌شود.";
                boolean schemaGap = faError != null && (faError.contains("پیدا نشد")
                        || faError.contains("تأیید نشده") || faError.contains("قابل تشخیص"));
                content.addView(schemaGap ? a.kit.unavailable(msg) : a.kit.error(msg, () -> render(content)), a.kit.lp(-1, -2));
            }
        };
        // Offline mode: the report comes from the last nightly copy on the phone, never from the server.
        if (a.settings.offlineMode()) cb.fail(OFFLINE_MISS);
        else a.repo.run(c -> {
            Meta m = new Meta(c);
            Queries.Q query = isExitPermitDaily(spec.id)
                    ? ExitPermitQueries.permitsOn(m, permitBusinessDate)
                    : ReportCatalog.query(m, spec.id, f);
            return applyMaps(m, spec.id, Repo.exec(c, query), f);
        }, cb);
    }

    /** Shown when offline and no nightly copy of this report exists yet. */
    static final String OFFLINE_MISS = "حالت آفلاین: این گزارش در بکاپ شبانه روی گوشی نیست؛ یک‌بار با اتصال باز کنید";

    /** Report-specific shaping shared by the live screen and the nightly offline copy. */
    public static List<Row> applyMaps(Meta m, String id, List<Row> rows) {
        return applyMaps(m, id, rows, null);
    }

    public static List<Row> applyMaps(Meta m, String id, List<Row> rows, Filter filter) {
        if ("visitor_scorecard".equals(id)) rows = VisitorScorecard.score(rows, filter);
        if ("expiry_watch".equals(id)) rows = AtiranSpecialReports.mapExpiry(rows);
        if ("staff_attendance".equals(id)) rows = AtiranSpecialReports.mapAttendance(rows);
        if ("yoy_sales".equals(id)) rows = mapYoY(rows);
        if ("aging".equals(id)) mapAging(rows, m);
        if ("unsettled".equals(id)) mapUnsettled(rows);
        if ("fleeing_customers".equals(id)) mapFleeing(rows);
        if ("dying_stock".equals(id)) rows = mapDying(rows);
        if ("fresh_debtors".equals(id)) rows = mapFresh(rows);
        return rows;
    }

    /** Key of an offline report copy: id plus range and search, so periods never mix. */
    public static String cacheKey(String id, Filter f) {
        String visitor = "visitor_scorecard".equals(id) ? String.valueOf(f.visitor) : "";
        return "cx_rep_" + id + "_"
                + Integer.toHexString((f.from + "|" + f.to + "|" + f.search + "|" + f.status + "|" + visitor).hashCode());
    }

    /** Without dif_date_alan the server sends days=−1: derive the delay from the due date. */
    static void mapUnsettled(List<Row> rows) {
        if (rows == null) return;
        String today = Jalali.todayStr();
        for (Row r : rows) {
            if (r.l("days") < 0) {
                int dd = Jalali.diffDays(r.s("dueDate"), today);
                r.put("days", dd < 0 ? 0 : dd);
            }
        }
    }

    /** Fleeing customers: the server sends daysAway=−1; derive it from the last-buy date. */
    static void mapFleeing(List<Row> rows) {
        if (rows == null) return;
        String today = Jalali.todayStr();
        for (Row r : rows) {
            if (r.l("daysAway") < 0) {
                int dd = Jalali.diffDays(r.s("lastBuy"), today);
                r.put("daysAway", dd < 0 ? 0 : dd);
            }
        }
    }

    /** Normalize aging rows (k-based or month-based) into bucket/amount/count. */
    static void mapAging(List<Row> rows, Meta m) {
        boolean useK = m.function("dif_date_alan");
        for (Row r : rows) {
            if (useK && r.has("k")) {
                int k = r.i("k");
                String b = k <= 0 ? "معوق (سررسید گذشته)" : k == 1 ? "۰ تا ۳۰ روز" : k == 2 ? "۳۱ تا ۶۰ روز"
                        : k == 3 ? "۶۱ تا ۹۰ روز" : "بیش از ۹۰ روز";
                r.put("bucket", b);
            } else if (r.has("month")) {
                r.put("bucket", monthBucket(r.s("month")));
            } else {
                r.put("bucket", "—");
            }
        }
    }

    /** Urgent only: items running out within 7 days (or already out), soonest first. */
    static List<Row> mapDying(List<Row> rows) {
        List<Row> out = new ArrayList<>();
        if (rows == null) return out;
        for (Row r : rows) {
            double dl = r.d("daysLeft");
            if ((dl >= 0 && dl <= 7) || r.d("vah") <= 0) out.add(r);
        }
        java.util.Collections.sort(out, (x, y) -> Double.compare(x.d("daysLeft"), y.d("daysLeft")));
        return out;
    }

    /** Fresh debtors: bought within the last 30 days. */
    static List<Row> mapFresh(List<Row> rows) {
        List<Row> out = new ArrayList<>();
        if (rows == null) return out;
        String cut = "";
        try {
            cut = Jalali.addDays(Jalali.todayStr(), -30);
        } catch (Exception ignored) { Diag.ignored("ReportsScreen:501", ignored); }
        for (Row r : rows) {
            String ls = Jalali.disp(r.s("lastSale"));
            if (!ls.isEmpty() && ls.compareTo(cut) >= 0) out.add(r);
        }
        return out;
    }

    /** Merge ~24 monthly rows into 12 month rows: this year vs last year + growth %. */
    static List<Row> mapYoY(List<Row> rows) {
        List<Row> out = new ArrayList<>();
        if (rows == null) return out;
        String y1 = "";
        for (Row r : rows) {
            String k = mon7(r.s("month"));
            if (k.length() == 7 && k.compareTo(y1) > 0) y1 = k.substring(0, 4);
        }
        if (y1.isEmpty()) return out;
        int y0;
        try {
            y0 = Integer.parseInt(y1) - 1;
        } catch (Exception e) {
            return out;
        }
        for (int m = 1; m <= 12; m++) {
            String mm = (m < 10 ? "0" : "") + m;
            double t = 0, l = 0;
            for (Row r : rows) {
                String k = mon7(r.s("month"));
                if ((y1 + "/" + mm).equals(k)) t += r.d("total");
                else if ((y0 + "/" + mm).equals(k)) l += r.d("total");
            }
            double g = l > 0.5 ? (t - l) * 100.0 / l : (t > 0.5 ? 100 : 0);
            Row r = new Row();
            String lab = Jalali.monthName(y1 + "/" + mm + "/01");
            r.put("mlab", lab.isEmpty() ? mm : lab);
            r.put("thisY", t);
            r.put("lastY", l);
            r.put("growth", Math.round(g * 10) / 10.0);
            out.add(r);
        }
        return out;
    }

    private static String mon7(String s) {
        s = s == null ? "" : s.trim();
        return s.length() >= 7 ? s.substring(0, 7) : "";
    }

    static String monthBucket(String month) {
        try {
            String t = Jalali.todayStr();
            int cy = Integer.parseInt(t.substring(0, 4));
            int cm = Integer.parseInt(t.substring(5, 7));
            int y = Integer.parseInt(month.substring(0, 4));
            int mm = Integer.parseInt(month.substring(5, 7));
            int diff = (cy * 12 + cm) - (y * 12 + mm);
            String rel = diff < 0 ? "آینده" : diff == 0 ? "ماه جاری" : diff == 1 ? "۱ ماه پیش" : Money.fa(String.valueOf(diff)) + " ماه پیش";
            return Money.fa(month) + " (" + rel + ")";
        } catch (Exception e) {
            return Money.fa(month);
        }
    }

    private void addExitPermitKpis(LinearLayout content, List<Row> rows) {
        long invoiceCount = 0;
        long allMissing = 0;
        long allFelMissing = 0;
        long reviewCount = 0;
        long exceptionCount = 0;
        long confirmed = 0;
        long unregistered = 0;
        long unknown = 0;
        long conflict = 0;
        long distributorMatch = 0;
        long distributorMismatch = 0;
        long distributorUnknown = 0;
        long visitorMissing = 0;
        long statusMissing = 0;
        long permitDataConflict = 0;
        long permitRowConflict = 0;
        if (rows != null) {
            for (Row row : rows) {
                invoiceCount += row.l("invoiceCount");
                allMissing += row.l("allMissingCount");
                allFelMissing += row.l("allFelMissingCount");
                reviewCount += row.l("amountReviewCount");
                exceptionCount += row.l("exceptionInvoiceCount");
                confirmed += row.l("deliveryConfirmedCount");
                unregistered += row.l("deliveryUnregisteredCount");
                unknown += row.l("deliveryUnknownCount");
                conflict += row.l("deliveryConflictCount");
                distributorMatch += row.l("distributorMatchCount");
                distributorMismatch += row.l("distributorMismatchCount");
                distributorUnknown += row.l("distributorUnknownCount");
                visitorMissing += row.l("visitorMissingCount");
                statusMissing += row.l("statusMissingCount");
                permitDataConflict += row.l("permitDataConflictCount");
                if (row.l("permitDataConflict") > 0) permitRowConflict++;
            }
        }
        int permitCount = rows == null ? 0 : rows.size(); // query groups by unique taraz.sh_taraz
        BigDecimal allTotal = ExitPermitEvidence.sumPresent(rows, "allTotal");
        BigDecimal allFelTotal = ExitPermitEvidence.sumPresent(rows, "allFelTotal");
        String allTotalLabel = invoiceCount == 0 ? "بدون فاکتور" : Money.rialExact(allTotal);
        String allFelTotalLabel = invoiceCount == 0 ? "بدون فاکتور" : Money.rialExact(allFelTotal);

        List<Kit.Kpi> kpis = new ArrayList<>();
        kpis.add(new Kit.Kpi("مجوز یکتا", Money.num(permitCount),
                "منبع: taraz؛ فقط مجوز صادرشده", Theme.GOLD));
        kpis.add(new Kit.Kpi("فاکتور جاری یکتا", Money.num(invoiceCount),
                "رتبه‌بندی rdf__؛ سپس active و Deleted", Theme.INFO));
        kpis.add(new Kit.Kpi("فاکتور نیازمند بررسی", Money.num(exceptionCount),
                "فاکتور یکتا با دست‌کم یک نشانهٔ نقص/تعارض", Theme.DANGER));
        kpis.add(new Kit.Kpi("جمع مقادیر ثبت‌شدهٔ all", allTotalLabel,
                Money.num(allMissing) + " فاکتور فاقد all", Theme.WARNING));
        kpis.add(new Kit.Kpi("جمع مقادیر ثبت‌شدهٔ all_fel", allFelTotalLabel,
                Money.num(allFelMissing) + " فاکتور فاقد all_fel", Theme.VIOLET));
        kpis.add(new Kit.Kpi("اختلاف یا نقص all/all_fel", Money.num(reviewCount),
                "سطرهای صفر از مقدار ناموجود جدا هستند", Theme.ROSE));

        LinearLayout card = a.kit.card(Theme.GOLD);
        card.addView(a.kit.kpiGrid(kpis, 2), a.kit.lp(-1, -2));
        card.addView(a.kit.gap(8));
        List<Kit.Kpi> delivery = new ArrayList<>();
        delivery.add(new Kit.Kpi("ثبت تأیید: تأییدشده", Money.num(confirmed), "TaeediehErsalFactor", Theme.SUCCESS));
        delivery.add(new Kit.Kpi("ثبت تأیید: ثبت‌نشده", Money.num(unregistered), "در جدول برای فاکتور ردیف نیافتیم", Theme.WARNING));
        delivery.add(new Kit.Kpi("ثبت تأیید: نامشخص", Money.num(unknown), "منبع/شناسه ناقص است", Theme.INFO));
        delivery.add(new Kit.Kpi("ثبت تأیید: متعارض", Money.num(conflict), "تکرار یا اختلاف موزع/منبع", Theme.DANGER));
        delivery.add(new Kit.Kpi("موزع مجوز و ثبت‌شده: مطابق", Money.num(distributorMatch), "taraz.mamorp_rdf در برابر RdfMamorPakhsh", Theme.SUCCESS));
        delivery.add(new Kit.Kpi("موزع: متفاوت", Money.num(distributorMismatch), "مقایسهٔ شناسه‌ها؛ نه نام نمایشی", Theme.DANGER));
        delivery.add(new Kit.Kpi("مقایسهٔ موزع: نامشخص", Money.num(distributorUnknown), "یک یا هر دو شناسه موجود نیست", Theme.WARNING));
        card.addView(a.kit.kpiGrid(delivery, 2), a.kit.lp(-1, -2));
        card.addView(a.kit.gap(8));
        card.addView(a.kit.hint("مبنای تاریخ مجوز: " + Money.fa(exitPermitBusinessDate) + " • "
                + "منابع: taraz.date__/mamorp_name، sailfact.shfacfo/rdf__/all/all_fel/vis_rdf/Status خام، "
                + "TaeediehErsalFactor.Shfacfo/RdfMamorPakhsh. زمان خوانش دستگاه در زیرعنوان گزارش ثبت شده است. "
                + "مبالغ آتیران ریال‌اند؛ واحد نمایشی فعلی «" + Money.unitName() + "» است. صفرِ ثبت‌شده صفر می‌ماند و خانهٔ NULL جداگانه شمرده می‌شود."), a.kit.lp(-1, -2));
        card.addView(a.kit.hint("Status فقط مقدار خام منبع است و تأیید حسابداری تلقی نمی‌شود. وصول واقعی، ماندهٔ مطالبات، تخصیص چک/قبض و مغایرت اقلام در این گزارش محاسبه نمی‌شوند؛ قواعد و پیوندهای زنده برای اثبات آن‌ها کافی نیست."), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("فیلدهای ناقص در زیرمجموعهٔ فاکتورها",
                Money.num(visitorMissing) + " ویزیتور ناموجود • " + Money.num(statusMissing)
                        + " Status خام ناموجود • " + Money.num(permitDataConflict) + " فاکتور با دادهٔ متعارض مجوز • "
                        + Money.num(permitRowConflict) + " مجوز با ردیف‌های متعارض taraz", Theme.WARNING), a.kit.lp(-1, -2));
        a.kit.addCard(content, card);
    }

    private void buildReport(LinearLayout content, final ReportCatalog.Spec spec, final List<Row> rows) {
        content.removeAllViews();
        content.addView(a.kit.btnGhost("‹ بازگشت به فهرست", Theme.GOLD, v -> onBack()), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));
        content.addView(reportHero("▤", spec.title, reportSubtitle(spec), sectionAccent(spec.section)), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
        filterBarInto(content, spec);
        content.addView(a.kit.gap(12));

        final boolean permitDaily = isExitPermitDaily(spec.id);
        if (permitDaily) addExitPermitKpis(content, rows);
        if (rows == null || rows.isEmpty()) {
            content.addView(a.kit.empty("ردیفی برای این گزارش یافت نشد", spec.needsRange ? "بازه را تغییر دهید" : null), a.kit.lp(-1, -2));
            return;
        }

        content.addView(a.exportBar(spec.title, reportSubtitle(spec), spec.cols, rows), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(12));

        if (spec.chart != ReportCatalog.C_NONE && !spec.chartX.isEmpty() && !spec.chartY.isEmpty()) {
            LinearLayout c = a.kit.card(sectionAccent(spec.section));
            final List<Charts.Point> pts = new ArrayList<>();
            int cap = spec.chart == ReportCatalog.C_DONUT ? 8 : 31;
            for (int i = 0; i < Math.min(cap, rows.size()); i++) {
                Row r = rows.get(i);
                boolean acc = "سرفصل‌ها".equals(spec.section);
                String x = acc ? Charts.trim(chartLabel(spec, r.s(spec.chartX)), 8) : chartLabel(spec, r.s(spec.chartX));
                double yv = r.d(spec.chartY);
                if (acc) {
                    // Gold family for the chart of accounts; negative balances stay in the danger colour.
                    pts.add(new Charts.Point(x, yv, yv < 0 ? Theme.DANGER : Charts.goldTone(i)));
                } else if (spec.chart == ReportCatalog.C_DONUT)
                    pts.add(new Charts.Point(x, yv, Charts.palette(i)));
                else pts.add(new Charts.Point(x, yv));
            }
            c.addView(a.kit.chartHead("نمودار", () -> {
                if (spec.chart == ReportCatalog.C_LINE) {
                    Charts.Area fh = new Charts.Area(a);
                    fh.setData(pts, sectionAccent(spec.section), Charts.COMPACT);
                    return fh;
                } else if (spec.chart == ReportCatalog.C_BARS) {
                    Charts.Bars fb = new Charts.Bars(a);
                    fb.setData(pts, Charts.COMPACT);
                    return fb;
                }
                Charts.Donut fd = new Charts.Donut(a);
                double fsum = 0;
                for (Row rr : rows) fsum += rr.d(spec.chartY);
                fd.setData(pts, "جمع", Money.compactRial(fsum));
                return fd;
            }), a.kit.lp(-1, -2));
            if (spec.chart == ReportCatalog.C_LINE) {
                Charts.Area ch = new Charts.Area(a);
                ch.setData(pts, sectionAccent(spec.section), Charts.COMPACT);
                c.addView(ch, new LinearLayout.LayoutParams(-1, Theme.dp(190)));
            } else if (spec.chart == ReportCatalog.C_BARS) {
                Charts.Bars ch = new Charts.Bars(a);
                ch.setData(pts, Charts.COMPACT);
                c.addView(ch, new LinearLayout.LayoutParams(-1, Theme.dp(220)));
            } else {
                Charts.Donut dn = new Charts.Donut(a);
                double sum = 0;
                for (Row r : rows) sum += r.d(spec.chartY);
                dn.setData(pts, "جمع", Money.compactRial(sum));
                c.addView(dn, new LinearLayout.LayoutParams(-1, Theme.dp(300)));
            }
            a.kit.addCard(content, c);
        }

        if (permitDaily) {
            addExitPermitQueueFilters(content, spec, rows);
            List<Row> visiblePermits = filteredExitPermitRows(rows, exitPermitQueueFilter);
            if (visiblePermits.isEmpty()) {
                content.addView(a.kit.empty("در این فیلتر مجوزی برای نمایش نیست", "فیلتر دیگری را انتخاب کنید؛ خروجی بالای صفحه همچنان همهٔ مجوزها را دارد"), a.kit.lp(-1, -2));
                return;
            }
            int show = Math.min(visiblePermits.size(), 300);
            for (int i = 0; i < show; i++) a.kit.addCard(content, exitPermitCard(visiblePermits.get(i)));
            if (visiblePermits.size() > show)
                content.addView(a.kit.hint("+" + Money.fa(String.valueOf(visiblePermits.size() - show)) + " مجوز دیگر در خروجی…"), a.kit.lp(-1, -2));
            return;
        }

        LinearLayout c = a.kit.card(Theme.GOLD);
        c.addView(a.kit.kv("تعداد ردیف", Money.fa(String.valueOf(rows.size())), Theme.TEXT), a.kit.lp(-1, -2));
        for (ReportCatalog.Col col : spec.cols) {
            if (col.type != ReportCatalog.T_MONEY) continue;
            BigDecimal sum = BigDecimal.ZERO;
            boolean hasRecordedValue = false;
            for (Row r : rows) {
                BigDecimal amount = r.bd(col.key);
                if (amount != null) { sum = sum.add(amount); hasRecordedValue = true; }
            }
            c.addView(a.kit.kv("جمع مقادیر ثبت‌شدهٔ " + col.title,
                    hasRecordedValue ? Money.rialExact(sum) : "ثبت نشده", Theme.GOLD_SOFT), a.kit.lp(-1, -2));
        }
        int show = Math.min(rows.size(), 300);
        final boolean callable = "fleeing_customers".equals(spec.id) || "cheque_reliability".equals(spec.id);
        c.addView(a.kit.dataTable(spec.cols, new ArrayList<>(rows.subList(0, show)),
                callable ? this::contactDialog : null), a.kit.lp(-1, -2));
        if (rows.size() > show)
            c.addView(a.kit.hint("+" + Money.fa(String.valueOf(rows.size() - show)) + " ردیف دیگر در PDF…"), a.kit.lp(-1, -2));
        LinearLayout.LayoutParams fp = a.kit.lp(-1, -2);
        fp.setMargins(0, Theme.dp(10), 0, 0);
        c.addView(a.exportBar(spec.title, reportSubtitle(spec), spec.cols, rows), fp);
        a.kit.addCard(content, c);
    }

    private void addExitPermitQueueFilters(LinearLayout content, final ReportCatalog.Spec spec,
                                           final List<Row> allRows) {
        List<Row> visible = filteredExitPermitRows(allRows, exitPermitQueueFilter);
        content.addView(a.kit.hint("صف استثناها • دلیل هر مورد همراه منبع فیلد؛ انتخاب فیلتر، ردیف‌های زیرین مجوزها را محدود می‌کند. خروجی بالا شامل همهٔ مجوزهاست."), a.kit.lp(-1, -2));
        String[] ids = {ExitPermitEvidence.FILTER_ALL, ExitPermitEvidence.FILTER_AMOUNT,
                ExitPermitEvidence.FILTER_UNREGISTERED, ExitPermitEvidence.FILTER_DISTRIBUTOR,
                ExitPermitEvidence.FILTER_UNKNOWN, ExitPermitEvidence.FILTER_FIELDS};
        String[] labels = {"همه", "مبلغ", "ثبت‌نشده", "موزع متعارض", "نامشخص", "فیلد ناقص"};
        for (int start = 0; start < ids.length; start += 3) {
            LinearLayout row = a.kit.h();
            for (int i = start; i < Math.min(start + 3, ids.length); i++) {
                final String id = ids[i];
                boolean selected = id.equals(exitPermitQueueFilter);
                android.widget.Button button = a.kit.btnGhost(labels[i], selected ? Theme.GOLD : Theme.MUTED, v -> {
                    exitPermitQueueFilter = id;
                    buildReport(contentRef, spec, allRows);
                });
                button.setTextSize(11f);
                button.setAlpha(selected ? 1f : 0.82f);
                row.addView(button, a.kit.wlp(1f));
                if (i < Math.min(start + 3, ids.length) - 1) row.addView(a.kit.space(5));
            }
            content.addView(row, a.kit.lp(-1, -2));
            content.addView(a.kit.gap(4));
        }
        content.addView(a.kit.hint("نمایش " + Money.num(visible.size()) + " از " + Money.num(allRows.size())
                + " مجوز • لمس هر مجوز برای ریزفاکتور و شواهد منبع"), a.kit.lp(-1, -2));
    }

    private static List<Row> filteredExitPermitRows(List<Row> rows, String filter) {
        List<Row> out = new ArrayList<>();
        if (rows == null) return out;
        for (Row row : rows) if (ExitPermitEvidence.matchesFilter(row, filter)) out.add(row);
        return out;
    }

    private static String permitExceptionSummary(Row permit) {
        List<String> reasons = new ArrayList<>();
        if (permit.l("amountReviewCount") > 0)
            reasons.add(Money.num(permit.l("amountReviewCount")) + " مبلغ ناقص/متفاوت (sailfact.all/all_fel)");
        if (permit.l("deliveryUnregisteredCount") > 0)
            reasons.add(Money.num(permit.l("deliveryUnregisteredCount")) + " بدون ردیف تأیید (TaeediehErsalFactor.Shfacfo)");
        if (permit.l("deliveryUnknownCount") > 0)
            reasons.add(Money.num(permit.l("deliveryUnknownCount")) + " وضعیت/شناسهٔ نامشخص (TaeediehErsalFactor.RdfMamorPakhsh / taraz.mamorp_rdf)");
        if (permit.l("deliveryConflictCount") > 0)
            reasons.add(Money.num(permit.l("deliveryConflictCount")) + " ثبت/موزع متعارض (TaeediehErsalFactor.Shfacfo/RdfMamorPakhsh / taraz.mamorp_rdf)");
        if (permit.l("distributorMismatchCount") > 0)
            reasons.add(Money.num(permit.l("distributorMismatchCount")) + " شناسهٔ موزع متفاوت (taraz در برابر TaeediehErsalFactor)");
        if (permit.l("distributorUnknownCount") > 0)
            reasons.add(Money.num(permit.l("distributorUnknownCount")) + " مقایسهٔ موزع نامشخص (taraz.mamorp_rdf / TaeediehErsalFactor.RdfMamorPakhsh)");
        if (permit.l("visitorMissingCount") > 0)
            reasons.add(Money.num(permit.l("visitorMissingCount")) + " ویزیتور ناموجود (sailfact.vis_rdf)");
        if (permit.l("statusMissingCount") > 0)
            reasons.add(Money.num(permit.l("statusMissingCount")) + " Status خام ناموجود (sailfact.Status)؛ بدون تفسیر حسابداری");
        if (permit.l("permitDataConflictCount") > 0 || permit.l("permitDataConflict") > 0)
            reasons.add("اطلاعات taraz بین ردیف‌ها متعارض است");
        if (reasons.isEmpty()) return "در این خوانش، استثنای قابل مشاهده‌ای نیست";
        StringBuilder out = new StringBuilder();
        for (String reason : reasons) {
            if (out.length() > 0) out.append(" • ");
            out.append(reason);
        }
        return out.toString();
    }

    /** Mobile-friendly one-card summary per permit; tapping drills into invoice-level evidence. */
    private View exitPermitCard(final Row permit) {
        long permitId = permit.l("permitId");
        String title = "مجوز خروج " + Money.fa(String.valueOf(permitId))
                + " • " + Jalali.dispFa(permit.s("permitDate"));
        LinearLayout card = a.kit.v();
        card.setBackground(Theme.card());
        card.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(12));
        Theme.lift(card, Theme.cardElevation());
        card.addView(a.kit.text(title, 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        card.addView(a.kit.gap(4));
        card.addView(a.kit.kv("خودرو • رانندهٔ مجوز",
                permit.s("vehicle", "—") + " • " + permit.s("driver", "—")), a.kit.lp(-1, -2));
        String planned = permit.s("plannedDistributor", "—");
        long plannedId = permit.l("plannedDistributorId");
        if (plannedId > 0) planned += " • شناسه " + Money.fa(String.valueOf(plannedId));
        card.addView(a.kit.kv("موزع مجوز / برنامه‌ریزی‌شده", planned), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("فاکتورهای جاری یکتا",
                Money.fa(String.valueOf(permit.l("invoiceCount")))), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("شمارهٔ فاکتورهای جاری", permit.s("invoiceNumbers", "بدون فاکتور")), a.kit.lp(-1, -2));
        String allLabel = "جمع مقادیر ثبت‌شدهٔ sailfact.all";
        long missingAll = permit.l("allMissingCount");
        if (missingAll > 0) allLabel += " • " + Money.num(missingAll) + " فاقد مقدار";
        card.addView(a.kit.kv(allLabel, permit.l("invoiceCount") == 0 ? "بدون فاکتور" : Money.rialExact(permit.bd("allTotal")), Theme.INFO), a.kit.lp(-1, -2));
        String felLabel = "جمع مقادیر ثبت‌شدهٔ sailfact.all_fel";
        long missingFel = permit.l("allFelMissingCount");
        if (missingFel > 0) felLabel += " • " + Money.num(missingFel) + " فاقد مقدار";
        card.addView(a.kit.kv(felLabel, permit.l("invoiceCount") == 0 ? "بدون فاکتور" : Money.rialExact(permit.bd("allFelTotal")), Theme.WARNING), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("اختلاف / مبلغ ناقص",
                Money.fa(String.valueOf(permit.l("amountReviewCount"))), Theme.DANGER), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("ثبت تأیید تحویل • تأییدشده",
                Money.num(permit.l("deliveryConfirmedCount")), Theme.SUCCESS), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("ثبت تأیید تحویل • ثبت‌نشده",
                Money.num(permit.l("deliveryUnregisteredCount")), Theme.WARNING), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("ثبت تأیید تحویل • نامشخص",
                Money.num(permit.l("deliveryUnknownCount")), Theme.INFO), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("ثبت تأیید تحویل • متعارض",
                Money.num(permit.l("deliveryConflictCount")), Theme.DANGER), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("مقایسهٔ شناسهٔ موزع • متفاوت / نامشخص",
                Money.num(permit.l("distributorMismatchCount")) + " / " + Money.num(permit.l("distributorUnknownCount")), Theme.WARNING), a.kit.lp(-1, -2));
        String queueReasons = permitExceptionSummary(permit);
        boolean hasPermitIssue = permit.l("exceptionInvoiceCount") > 0
                || permit.l("permitDataConflict") > 0 || permit.l("permitDataConflictCount") > 0;
        card.addView(a.kit.kv("دلیل رسیدگی • با منبع فیلد",
                queueReasons, hasPermitIssue ? Theme.DANGER : Theme.SUCCESS), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("فاکتورهای با فیلد ناقص/تعارض",
                Money.num(permit.l("visitorMissingCount")) + " ویزیتور • "
                        + Money.num(permit.l("statusMissingCount")) + " Status خام • "
                        + Money.num(permit.l("permitDataConflictCount")) + " دادهٔ مجوز", Theme.WARNING), a.kit.lp(-1, -2));
        TextView action = a.kit.text("نمایش ریز فاکتور، ویزیتور و وضعیت/موزع ثبت‌شده در تأیید تحویل", 11.5f, Theme.GOLD_SOFT, true);
        action.setGravity(Gravity.RIGHT);
        card.addView(action, a.kit.lp(-1, -2));
        card.setContentDescription(title + "؛ بازکردن ریز فاکتورها، ویزیتور و تأیید تحویل");
        Theme.pressable(card);
        card.setOnClickListener(v -> showExitPermitInvoices(permit));
        return card;
    }

    /** Drill from a permit into its current invoices and the evidence behind every exception. */
    private void showExitPermitInvoices(Row permit) {
        final long permitId = permit.l("permitId");
        if (permitId <= 0) {
            a.kit.toast("شمارهٔ مجوز برای بازکردن ریز فاکتورها معتبر نیست");
            return;
        }
        a.repo.run(c -> {
            Meta m = new Meta(c);
            return Repo.exec(c, ExitPermitQueries.invoicesForPermit(m, permitId));
        }, new Repo.Cb<List<Row>>() {
            @Override public void ok(List<Row> invoices) {
                showExitPermitInvoiceDialog(permit, invoices == null ? new ArrayList<>() : invoices);
            }

            @Override public void fail(String error) {
                a.kit.toast("ریز فاکتورهای مجوز بارگذاری نشد: " + error);
            }
        });
    }

    private void showExitPermitInvoiceDialog(final Row permit, final List<Row> invoices) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.setFillViewport(true);
        final LinearLayout body = a.kit.v();
        body.setPadding(Theme.dp(12), Theme.dp(8), Theme.dp(12), Theme.dp(12));
        scroll.addView(body, new android.widget.ScrollView.LayoutParams(-1, -2));
        renderExitPermitInvoiceDialog(body, permit, invoices, ExitPermitEvidence.FILTER_ALL);
        new android.app.AlertDialog.Builder(a)
                .setTitle("ریز فاکتورهای مجوز " + Money.fa(permit.s("permitId")))
                .setView(scroll)
                .setPositiveButton("بستن", null)
                .show();
    }

    private void renderExitPermitInvoiceDialog(final LinearLayout body, final Row permit,
                                               final List<Row> invoices, String selectedFilter) {
        body.removeAllViews();
        LinearLayout summary = a.kit.card(Theme.GOLD);
        summary.addView(a.kit.kv("تاریخ مبنای مجوز • taraz.date__",
                Jalali.dispFa(permit.s("permitDate")), Theme.TEXT), a.kit.lp(-1, -2));
        summary.addView(a.kit.kv("خودرو / رانندهٔ ثبت‌شده در taraz",
                permit.s("vehicle", "—") + " • " + permit.s("driver", "—"), Theme.TEXT), a.kit.lp(-1, -2));
        summary.addView(a.kit.kv("موزع برنامه‌ریزی‌شده • taraz.mamorp_name / mamorp_rdf",
                permit.s("plannedDistributor", "—") + " • "
                        + (permit.has("plannedDistributorId") ? "شناسه " + Money.fa(permit.s("plannedDistributorId")) : "شناسه ناموجود"), Theme.INFO), a.kit.lp(-1, -2));
        summary.addView(a.kit.kv("فاکتور جاری یکتا / فاکتورهای نیازمند بررسی",
                Money.num(permit.l("invoiceCount")) + " / " + Money.num(permit.l("exceptionInvoiceCount")), Theme.WARNING), a.kit.lp(-1, -2));
        summary.addView(a.kit.kv("جمع مقادیر ثبت‌شدهٔ sailfact.all",
                permit.l("invoiceCount") == 0 ? "بدون فاکتور" : Money.rialExact(permit.bd("allTotal")), Theme.INFO), a.kit.lp(-1, -2));
        summary.addView(a.kit.kv("جمع مقادیر ثبت‌شدهٔ sailfact.all_fel",
                permit.l("invoiceCount") == 0 ? "بدون فاکتور" : Money.rialExact(permit.bd("allFelTotal")), Theme.WARNING), a.kit.lp(-1, -2));
        summary.addView(a.kit.hint(permitExceptionSummary(permit)), a.kit.lp(-1, -2));
        a.kit.addCard(body, summary);
        body.addView(a.kit.hint("شواهد: sailfact.vis_rdf / Status خام / all / all_fel؛ موزع مجوز از taraz؛ ثبت تأیید تحویل و RdfMamorPakhsh از TaeediehErsalFactor. نبود ردیف، نبودِ ثبت در این جدول است و وقوع/عدم وقوع فیزیکی تحویل را ثابت نمی‌کند."), a.kit.lp(-1, -2));
        body.addView(a.kit.hint("Status فقط مقدار خام منبع است و به تأیید حسابداری ترجمه نمی‌شود. دریافت واقعی، مانده، تخصیص چک/قبض و مغایرت اقلام محاسبه نشده‌اند."), a.kit.lp(-1, -2));

        String[] ids = {ExitPermitEvidence.FILTER_ALL, ExitPermitEvidence.FILTER_AMOUNT,
                ExitPermitEvidence.FILTER_UNREGISTERED, ExitPermitEvidence.FILTER_DISTRIBUTOR,
                ExitPermitEvidence.FILTER_UNKNOWN, ExitPermitEvidence.FILTER_FIELDS};
        String[] labels = {"همه", "مبلغ", "ثبت‌نشده", "موزع متعارض", "نامشخص", "فیلد ناقص"};
        for (int start = 0; start < ids.length; start += 3) {
            LinearLayout row = a.kit.h();
            for (int i = start; i < Math.min(start + 3, ids.length); i++) {
                final String id = ids[i];
                boolean selected = id.equals(selectedFilter);
                android.widget.Button button = a.kit.btnGhost(labels[i], selected ? Theme.GOLD : Theme.MUTED,
                        v -> renderExitPermitInvoiceDialog(body, permit, invoices, id));
                button.setTextSize(11f);
                button.setAlpha(selected ? 1f : 0.82f);
                row.addView(button, a.kit.wlp(1f));
                if (i < Math.min(start + 3, ids.length) - 1) row.addView(a.kit.space(5));
            }
            body.addView(row, a.kit.lp(-1, -2));
            body.addView(a.kit.gap(4));
        }

        List<Row> visible = new ArrayList<>();
        for (Row invoice : invoices) if (ExitPermitEvidence.matchesFilter(invoice, selectedFilter)) visible.add(invoice);
        body.addView(a.kit.hint("نمایش " + Money.num(visible.size()) + " از " + Money.num(invoices.size())
                + " فاکتور جاری یکتا"), a.kit.lp(-1, -2));
        if (visible.isEmpty()) {
            body.addView(a.kit.empty(invoices.isEmpty() ? "فاکتور جاری فعال و حذف‌نشده‌ای پیدا نشد" : "فاکتوری در این فیلتر نیست", null), a.kit.lp(-1, -2));
            return;
        }

        ReportCatalog.Spec summarySpec = ReportCatalog.byId("exit_permit_daily");
        String subtitle = (summarySpec == null ? "" : reportSubtitle(summarySpec))
                + " • ریز فاکتورهای مجوز " + Money.fa(permit.s("permitId"));
        body.addView(a.exportBar("شواهد فاکتورهای مجوز " + Money.fa(permit.s("permitId")),
                subtitle, EXIT_PERMIT_INVOICE_COLS, visible), a.kit.lp(-1, -2));
        body.addView(a.kit.gap(8));
        int show = Math.min(visible.size(), 150);
        for (int i = 0; i < show; i++) a.kit.addCard(body, exitPermitInvoiceCard(visible.get(i)));
        if (visible.size() > show)
            body.addView(a.kit.hint("+" + Money.num(visible.size() - show) + " فاکتور دیگر در PDF/Excel/Word خروجی می‌شود"), a.kit.lp(-1, -2));
    }

    private View exitPermitInvoiceCard(Row invoice) {
        int deliveryState = invoice.i("deliveryStateCode");
        int accent = deliveryState == ExitPermitEvidence.DELIVERY_CONFLICT ? Theme.DANGER
                : (deliveryState == ExitPermitEvidence.DELIVERY_CONFIRMED ? Theme.SUCCESS : Theme.WARNING);
        LinearLayout card = a.kit.card(accent);
        card.addView(a.kit.text("فاکتور " + Money.fa(invoice.s("invoiceNo", "—"))
                + " • " + Jalali.dispFa(invoice.s("invoiceDate")), 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        String visitorId = invoice.has("visitorId") ? " • شناسه " + Money.fa(invoice.s("visitorId")) : " • شناسه ناموجود";
        card.addView(a.kit.kv("ویزیتور فاکتور • sailfact.vis_rdf",
                invoice.s("visitor", "بدون ویزیتور") + visitorId, Theme.INFO), a.kit.lp(-1, -2));
        String plannedId = invoice.has("plannedDistributorId")
                ? " • شناسه " + Money.fa(invoice.s("plannedDistributorId")) : " • شناسه ناموجود/متعارض";
        card.addView(a.kit.kv("موزع مجوز / برنامه‌ریزی‌شده • taraz.mamorp_name / mamorp_rdf",
                invoice.s("plannedDistributor", "نام ثبت‌نشده") + plannedId, Theme.INFO), a.kit.lp(-1, -2));
        String confirmedId = invoice.has("confirmedDistributorId")
                ? " • شناسه " + Money.fa(invoice.s("confirmedDistributorId")) : " • شناسه ناموجود";
        card.addView(a.kit.kv("موزع ثبت‌شده در ردیف تأیید • TaeediehErsalFactor.RdfMamorPakhsh",
                invoice.s("confirmedDistributor", "ثبت نشده/نامشخص") + confirmedId, Theme.WARNING), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("وضعیت ثبت تأیید تحویل",
                invoice.s("deliveryStatus", ExitPermitEvidence.deliveryLabel(deliveryState)), accent), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("مقایسهٔ شناسهٔ موزع مجوز با موزع ثبت‌شده",
                invoice.s("distributorComparison", "نامشخص"),
                invoice.i("distributorComparisonCode") == ExitPermitEvidence.DISTRIBUTOR_MISMATCH
                        || invoice.i("distributorComparisonCode") == ExitPermitEvidence.DISTRIBUTOR_CONFLICT ? Theme.DANGER : Theme.INFO), a.kit.lp(-1, -2));
        card.addView(a.kit.hint("دلیل / منبع: " + invoice.s("deliveryReason", "وضعیت منبع موجود نیست")), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("all • sailfact.all",
                Money.rialExact(invoice.bd("allAmount")), Theme.INFO), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("all_fel • sailfact.all_fel",
                Money.rialExact(invoice.bd("allFelAmount")), Theme.WARNING), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("اختلاف all − all_fel • فقط اگر هر دو مقدار موجود باشند",
                Money.rialExact(invoice.bd("allDelta")), Theme.TEXT), a.kit.lp(-1, -2));
        String statusAvailability = "در schema موجود است".equals(invoice.s("invoiceStatusAvailable"))
                ? "مقدار خام: " + (invoice.has("invoiceStatusRaw") ? Money.fa(invoice.s("invoiceStatusRaw")) : "NULL/ثبت‌نشده")
                : invoice.s("invoiceStatusAvailable", "وضعیت schema نامشخص");
        card.addView(a.kit.kv("sailfact.Status • مقدار خام، بدون تفسیر",
                statusAvailability, Theme.MUTED), a.kit.lp(-1, -2));
        List<String> reasons = ExitPermitEvidence.exceptionReasons(invoice);
        if (!reasons.isEmpty()) {
            StringBuilder lines = new StringBuilder();
            for (String reason : reasons) {
                if (lines.length() > 0) lines.append("\n");
                lines.append("• ").append(reason);
            }
            card.addView(a.kit.hint("نیازمند بررسی:\n" + lines), a.kit.lp(-1, -2));
        } else {
            card.addView(a.kit.hint("در فیلدهای قابل مشاهده، استثنایی برای این فاکتور یافت نشد؛ این گزارش تأیید حسابداری یا وصول را نتیجه‌گیری نمی‌کند."), a.kit.lp(-1, -2));
        }
        return card;
    }

    /** Tap-to-call: phone + SMS actions for customer rows that carry a mobile number. */
    private void contactDialog(Row r) {
        String name = r.has("customer") ? r.s("customer") : r.s("name");
        String cell = ir.meelano.manager.core.Money.en(r.s("cell")).replaceAll("[^0-9+]", "");
        if (cell.isEmpty()) {
            a.kit.toast("شماره همراهی برای این مشتری ثبت نشده است");
            return;
        }
        android.widget.LinearLayout body = a.kit.v();
        body.setPadding(Theme.dp(16), Theme.dp(16), Theme.dp(16), Theme.dp(16));
        body.addView(a.kit.text(name.isEmpty() ? "مشتری" : name, 15f, Theme.TEXT, true), a.kit.lp(-1, -2));
        body.addView(a.kit.text(ir.meelano.manager.core.Money.fa(cell), 13f, Theme.GOLD_SOFT, true), a.kit.lp(-1, -2));
        body.addView(a.kit.gap(10));
        final android.app.AlertDialog[] box = new android.app.AlertDialog[1];
        android.widget.LinearLayout row = a.kit.h();
        row.addView(a.kit.btn("📞 تماس", v -> {
            box[0].dismiss();
            try {
                a.startActivity(new android.content.Intent(android.content.Intent.ACTION_DIAL,
                        android.net.Uri.parse("tel:" + cell)));
            } catch (Exception e) {
                a.kit.toast("تماس ممکن نشد");
            }
        }), a.kit.wlp(1f));
        row.addView(a.kit.space(8));
        row.addView(a.kit.btnGhost("✉ پیامک", Theme.INFO, v -> {
            box[0].dismiss();
            try {
                a.startActivity(new android.content.Intent(android.content.Intent.ACTION_SENDTO,
                        android.net.Uri.parse("smsto:" + cell)));
            } catch (Exception e) {
                a.kit.toast("پیامک ممکن نشد");
            }
        }), a.kit.wlp(1f));
        body.addView(row, a.kit.lp(-1, -2));
        box[0] = a.kit.dialog("پیگیری مشتری", body, true);
        box[0].show();
    }

    private String chartLabel(ReportCatalog.Spec spec, String x) {
        if (x == null) return "";
        try {
            if ("day".equals(spec.chartX)) return Jalali.shortLabel(x);
            if ("month".equals(spec.chartX)) return Jalali.monthName(x + "/01") + " " + Money.fa(x.substring(0, 4));
        } catch (Exception ignored) { Diag.ignored("ReportsScreen:691", ignored); }
        String t = Money.fa(x);
        return t.length() > 16 ? t.substring(0, 16) + "…" : t;
    }
}
