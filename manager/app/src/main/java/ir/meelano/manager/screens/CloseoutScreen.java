package ir.meelano.manager.screens;

import ir.meelano.manager.core.Diag;
import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import ir.meelano.manager.MainActivity;
import ir.meelano.manager.core.AtiranAuth;
import ir.meelano.manager.core.AtiranSchema;
import ir.meelano.manager.core.CloseoutDb;
import ir.meelano.manager.core.HandoverDb;
import ir.meelano.manager.core.Jalali;
import ir.meelano.manager.core.MasterQueries;
import ir.meelano.manager.core.Money;
import ir.meelano.manager.core.MoneyBreakdown;
import ir.meelano.manager.core.MoneyQueries;
import ir.meelano.manager.core.Queries;
import ir.meelano.manager.data.Atiran;
import ir.meelano.manager.data.Meta;
import ir.meelano.manager.data.Repo;
import ir.meelano.manager.data.Row;
import ir.meelano.manager.ui.Kit;
import ir.meelano.manager.ui.Theme;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;

/** Manager's day-close checklist: reconciles separate Atiran books without inventing links. */
public class CloseoutScreen extends Screen {
    private String day = Jalali.todayStr();
    private LinearLayout content;
    private Data current;

    private static final class Data {
        Row sales = new Row();
        Row receipts = new Row();
        Row payments = new Row();
        Row deliveries = new Row();
        List<Row> salesStatus = new ArrayList<>();
        List<Row> returns = new ArrayList<>();
        List<Row> incomingChecks = new ArrayList<>();
        List<Row> outgoingChecks = new ArrayList<>();
        Map<String, String> notes = new LinkedHashMap<>();
        JSONObject closed;
        List<JSONObject> closeHistory = new ArrayList<>();
        boolean sharedHandover;
        boolean deliveryQueryOk;
        boolean closeTable;
        boolean closeHistoryTable;
    }

    public CloseoutScreen(MainActivity a) { super(a); }
    @Override public String id() { return "closeout"; }
    @Override public String title() { return "بستن روز"; }
    @Override public String glyph() { return "☑"; }
    @Override public int accent() { return Theme.GOLD; }

    @Override public void render(LinearLayout content) {
        this.content = content;
        load();
    }

    private void load() {
        if (content == null) return;
        content.removeAllViews();
        content.addView(a.kit.hero(glyph(), title(),
                "تطبیق برای " + Money.fa(day) + " • مبالغ با واحد انتخاب‌شده", accent()), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
        LinearLayout top = a.kit.card(Theme.STEEL);
        LinearLayout row = a.kit.h();
        row.addView(a.kit.text("تاریخ: " + Money.fa(day), 13f, Theme.TEXT, true), a.kit.wlp(1f));
        row.addView(a.kit.btnGhost("انتخاب", Theme.GOLD, v -> a.kit.dateDialog(
                "تاریخ بستن روز", day, picked -> { day = Jalali.normalizeDate(picked); load(); })), a.kit.lp(-2, -2));
        top.addView(row, a.kit.lp(-1, -2));
        top.addView(a.kit.gap(6));
        top.addView(a.kit.btn("⟳ تازه‌سازی", v -> load()), a.kit.lp(-1, -2));
        content.addView(top, a.kit.lp(-1, -2));
        content.addView(a.kit.loading("در حال خواندن دفاتر روز…"), a.kit.lp(-1, -2));

        final String selected = day;
        a.repo.run(c -> loadData(c, selected), new Repo.Cb<Data>() {
            @Override public void ok(Data d) {
                if (content == null || !selected.equals(day)) return;
                current = d;
                build(d);
            }
            @Override public void fail(String faError) {
                if (content == null || !selected.equals(day)) return;
                content.removeAllViews();
                content.addView(a.kit.hero(glyph(), title(), "تطبیق برای " + Money.fa(day), accent()),
                        a.kit.lp(-1, -2));
                content.addView(a.kit.gap(8));
                content.addView(a.kit.error(faError, () -> load()), a.kit.lp(-1, -2));
            }
        });
    }

    private Data loadData(Connection c, String selected) {
        final Data d = new Data();
        Meta m = new Meta(c);
        ir.meelano.manager.core.Filter f = new ir.meelano.manager.core.Filter();
        f.from = selected;
        f.to = selected;
        f.top = 500;
        f.page = 0;
        d.sales = safe(d, "فروش", conn -> Repo.one(conn, Queries.factorSummary(m, true, f)), new Row(), c);
        d.receipts = safe(d, "دریافت‌ها", conn -> Repo.one(conn, MoneyQueries.darSummary(m, f, 0)), new Row(), c);
        d.payments = safe(d, "پرداخت‌ها", conn -> Repo.one(conn, MoneyQueries.darSummary(m, f, 1)), new Row(), c);
        d.salesStatus = safe(d, "وضعیت تأیید فاکتورها", conn -> Repo.exec(conn,
                Queries.factorStatusSummary(m, true, selected, selected)), new ArrayList<Row>(), c);
        d.returns = safe(d, "اسناد برگشتی", conn -> Repo.exec(conn, MasterQueries.returnsByKindOn(m, f)),
                new ArrayList<Row>(), c);
        d.incomingChecks = safe(d, "چک‌های دریافتیِ ثبت‌شده در روز", conn -> Repo.exec(conn,
                MoneyQueries.chequeListOn(m, true, f)), new ArrayList<Row>(), c);
        d.outgoingChecks = safe(d, "چک‌های پرداختیِ ثبت‌شده در روز", conn -> Repo.exec(conn,
                MoneyQueries.chequeListOn(m, false, f)), new ArrayList<Row>(), c);
        HandoverDb.ensure(c);
        d.sharedHandover = HandoverDb.available(c);
        d.deliveries = safe(d, "فاکتورهای روز و وضعیت تحویل", conn -> Repo.one(conn,
                MasterQueries.whDeliverySummary(m, selected, d.sharedHandover)), new Row(), c);
        d.deliveryQueryOk = !d.notes.containsKey("فاکتورهای روز و وضعیت تحویل");
        CloseoutDb.ensure(c);
        d.closeTable = CloseoutDb.available(c);
        if (d.closeTable) d.closed = CloseoutDb.find(c, selected);
        else d.notes.put("ثبت بستن روز", "جدول جانبی Meelano قابل خواندن نیست؛ تطبیق فقط نمایش داده می‌شود.");
        d.closeHistoryTable = CloseoutDb.historyAvailable(c);
        if (d.closeHistoryTable) {
            try {
                d.closeHistory = CloseoutDb.history(c, selected, 10);
            } catch (Exception e) {
                d.closeHistoryTable = false;
                d.notes.put("تاریخچهٔ بستن روز", e.getMessage() == null
                        ? Atiran.diagnose(e) : e.getMessage());
            }
        }
        return d;
    }

    private <T> T safe(Data d, String label, Repo.Task<T> task, T fallback, Connection c) {
        try {
            return task.run(c);
        } catch (Exception e) {
            String message = e.getMessage();
            d.notes.put(label, message == null || message.trim().isEmpty()
                    ? Atiran.diagnose(e) : message);
            return fallback;
        }
    }

    private void build(Data d) {
        content.removeAllViews();
        LinearLayout top = a.kit.card(Theme.STEEL);
        LinearLayout row = a.kit.h();
        row.addView(a.kit.text("تطبیق روز " + Money.fa(day), 13f, Theme.TEXT, true), a.kit.wlp(1f));
        row.addView(a.kit.btnGhost("تغییر تاریخ", Theme.GOLD, v -> a.kit.dateDialog(
                "تاریخ بستن روز", day, picked -> { day = Jalali.normalizeDate(picked); load(); })), a.kit.lp(-2, -2));
        top.addView(row, a.kit.lp(-1, -2));
        top.addView(a.kit.gap(6));
        top.addView(a.kit.btn("⟳ تازه‌سازی", v -> load()), a.kit.lp(-1, -2));
        content.addView(top, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));

        if (!d.notes.isEmpty()) {
            LinearLayout warning = a.kit.card(Theme.WARNING);
            warning.addView(a.kit.text("برخی دفاتر در دسترس نبودند", 13f, Theme.TEXT, true), a.kit.lp(-1, -2));
            for (Map.Entry<String, String> e : d.notes.entrySet())
                warning.addView(a.kit.kv(e.getKey(), e.getValue(), Theme.WARNING), a.kit.lp(-1, -2));
            content.addView(warning, a.kit.lp(-1, -2));
            content.addView(a.kit.gap(8));
        }

        LinearLayout sales = a.kit.card(Theme.GOLD);
        sales.addView(a.kit.sectionHead("فروش و تأیید فاکتور", "فاکتورها ›", v -> a.nav("sales")), a.kit.lp(-1, -2));
        sales.addView(a.kit.kv("مجموع فروش", money(d, "فروش", d.sales.bd("total")), Theme.GOLD), a.kit.lp(-1, -2));
        sales.addView(a.kit.kv("تعداد فاکتور", count(d, "فروش", d.sales.l("docs")) + " فقره",
                Theme.TEXT), a.kit.lp(-1, -2));
        sales.addView(a.kit.kv("دریافتیِ ثبت‌شده روی فاکتورها", money(d, "فروش", d.sales.bd("paid")),
                Theme.SUCCESS), a.kit.lp(-1, -2));
        sales.addView(a.kit.kv("ماندهٔ اعلام‌شده روی فاکتورها", money(d, "فروش", d.sales.bd("remain")),
                Theme.WARNING), a.kit.lp(-1, -2));
        if (d.notes.containsKey("وضعیت تأیید فاکتورها"))
            sales.addView(a.kit.hint("ریز وضعیت تأیید فاکتورها در دسترس نیست."), a.kit.lp(-1, -2));
        for (Row r : d.salesStatus) {
            sales.addView(a.kit.kv(r.s("label"), Money.fa(String.valueOf(r.l("docs"))) + " فاکتور • "
                    + Money.compactRial(r.bd("total")), Theme.INFO), a.kit.lp(-1, -2));
        }
        content.addView(sales, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));

        LinearLayout money = a.kit.card(Theme.SUCCESS);
        money.addView(a.kit.sectionHead("دریافت و پرداختِ ثبت‌شده در روز", null, null), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("قبض‌های دریافت", count(d, "دریافت‌ها", d.receipts.l("count"))
                + " قبض • " + money(d, "دریافت‌ها", d.receipts.bd("total")), Theme.SUCCESS), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("ترکیب دریافت", composition(d, "دریافت‌ها", d.receipts), Theme.TEXT), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("کنترل مبلغ دریافت", breakdownStatus(d, "دریافت‌ها", d.receipts),
                breakdownAccent(d, "دریافت‌ها", d.receipts)), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("قبض‌های پرداخت", count(d, "پرداخت‌ها", d.payments.l("count"))
                + " قبض • " + money(d, "پرداخت‌ها", d.payments.bd("total")), Theme.DANGER), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("ترکیب پرداخت", composition(d, "پرداخت‌ها", d.payments), Theme.TEXT), a.kit.lp(-1, -2));
        money.addView(a.kit.kv("کنترل مبلغ پرداخت", breakdownStatus(d, "پرداخت‌ها", d.payments),
                breakdownAccent(d, "پرداخت‌ها", d.payments)), a.kit.lp(-1, -2));
        money.addView(a.kit.hint("کنترل تفکیک فقط جمع قبض را با نقد، کارت، حواله و چک می‌سنجد؛ اختلاف می‌تواند «تخفیف/سایر مبلغ» باشد و به‌تنهایی خطا محسوب نمی‌شود."),
                a.kit.lp(-1, -2));
        String differenceText = d.notes.containsKey("دریافت‌ها") || d.notes.containsKey("فروش")
                ? "قابل محاسبه نیست؛ یکی از دفاتر در دسترس نیست"
                : Money.compactRial(amountOrZero(d.receipts.bd("total")).subtract(amountOrZero(d.sales.bd("paid"))));
        money.addView(a.kit.hint("فاصلهٔ تشخیصی دریافت قبض‌ها با «دریافتیِ روی فاکتورهای همان روز»: "
                + differenceText
                + " • این اختلاف الزاماً خطا نیست؛ قبض می‌تواند بابت بدهی قدیمی یا فروش روز دیگری باشد."),
                a.kit.lp(-1, -2));
        content.addView(money, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));

        addChecks("چک‌های دریافتی ثبت‌شده", "چک‌های دریافتیِ ثبت‌شده در روز", d.incomingChecks, Theme.INFO, d, true);
        addChecks("چک‌های پرداختی ثبت‌شده", "چک‌های پرداختیِ ثبت‌شده در روز", d.outgoingChecks, Theme.DANGER, d, false);
        addReturns(d.returns, d);
        addDeliveries(d);
        addCloseAction(d);
        addHistory(d);
        content.addView(a.kit.gap(8));
        content.addView(a.kit.hint("بستن روز یک ثبت مدیریتی در جدول جانبی Meelano است؛ اعداد و اسناد آتیران تغییر نمی‌کنند. "
                + "مبالغ با واحد «" + Money.unitName() + "» نمایش داده شده‌اند."), a.kit.lp(-1, -2));
    }

    private void addChecks(String title, String source, List<Row> rows, int accent, Data d, boolean incoming) {
        LinearLayout card = a.kit.card(accent);
        long count = rows == null ? 0 : rows.size();
        BigDecimal total = sum(rows);
        card.addView(a.kit.sectionHead(title, "چک‌ها ›", v -> a.nav("cheques")), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("جمع", count(d, source, count) + " فقره • "
                + money(d, source, total), accent), a.kit.lp(-1, -2));
        if (d.notes.containsKey(source)) card.addView(a.kit.hint("فهرست چک‌های روز در دسترس نیست؛ جمع صفر فرض نشود."),
                a.kit.lp(-1, -2));
        else if (rows == null || rows.isEmpty()) card.addView(a.kit.hint("موردی برای این روز ثبت نشده است"), a.kit.lp(-1, -2));
        else {
            for (int i = 0; i < Math.min(5, rows.size()); i++) {
                Row r = rows.get(i);
                String status = r.s("statusLabel");
                if (status.isEmpty()) status = incoming
                        ? AtiranSchema.chequeInStatusFa(r.s("st"), r.s("back"))
                        : AtiranSchema.chequeOutStatusFa(r.s("st"));
                String eventDate = Jalali.disp(r.s("getdate"));
                String dueDate = Jalali.disp(r.s("sardate"));
                if (!eventDate.isEmpty()) eventDate = Money.fa(eventDate);
                if (!dueDate.isEmpty()) dueDate = Money.fa(dueDate);
                String extra = Money.compactRial(r.bd("amount"));
                if (!eventDate.isEmpty()) extra += " • " + (incoming ? "دریافت " : "صدور ") + eventDate;
                if (!dueDate.isEmpty()) extra += " • سررسید " + dueDate;
                if (!status.isEmpty()) extra += " • " + status;
                card.addView(a.kit.kv("چک " + r.s("num") + " • " + r.s("customer"), extra,
                        accent), a.kit.lp(-1, -2));
            }
            if (rows.size() > 5) card.addView(a.kit.hint("و "
                    + Money.fa(String.valueOf(rows.size() - 5)) + " مورد دیگر در فهرست چک‌ها"), a.kit.lp(-1, -2));
        }
        content.addView(card, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
    }

    private void addReturns(List<Row> rows, Data d) {
        LinearLayout card = a.kit.card(Theme.WARNING);
        long n = 0;
        BigDecimal sum = BigDecimal.ZERO;
        if (rows != null) for (Row r : rows) { n += r.l("docs"); sum = sum.add(amountOrZero(r.bd("total"))); }
        card.addView(a.kit.sectionHead("اسناد برگشتی", "برگشتی‌ها ›", v -> a.nav("reports")), a.kit.lp(-1, -2));
        card.addView(a.kit.kv("تعداد و مبلغ", count(d, "اسناد برگشتی", n) + " سند • "
                + money(d, "اسناد برگشتی", sum), Theme.WARNING), a.kit.lp(-1, -2));
        if (d.notes.containsKey("اسناد برگشتی")) card.addView(a.kit.hint("دفتر برگشتی در دسترس نیست؛ جمع صفر فرض نشود."),
                a.kit.lp(-1, -2));
        else if (rows == null || rows.isEmpty()) card.addView(a.kit.hint("برگشتی‌ای برای این روز پیدا نشد"), a.kit.lp(-1, -2));
        else for (Row r : rows)
            card.addView(a.kit.kv(r.s("label"), Money.fa(String.valueOf(r.l("docs")))
                    + " سند • " + Money.compactRial(r.bd("total")), Theme.TEXT), a.kit.lp(-1, -2));
        content.addView(card, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
    }

    private void addDeliveries(Data d) {
        Row r = d.deliveries == null ? new Row() : d.deliveries;
        LinearLayout card = a.kit.card(Theme.VIOLET);
        card.addView(a.kit.sectionHead("تحویل فاکتورهای روز", "تحویل‌ها ›", v -> a.nav("tahvil")), a.kit.lp(-1, -2));
        if (!d.deliveryQueryOk) {
            card.addView(a.kit.kv("کل فاکتورها", "اطلاعات در دسترس نیست", Theme.WARNING), a.kit.lp(-1, -2));
            card.addView(a.kit.hint("فهرست فاکتورهای روز خوانده نشد؛ تعداد و مبلغ تحویل‌ها نامشخص است."),
                    a.kit.lp(-1, -2));
        } else {
            card.addView(a.kit.kv("کل فاکتورها", Money.fa(String.valueOf(r.l("totalDocs")))
                    + " فقره • " + Money.compactRial(r.bd("totalAmount")), Theme.TEXT), a.kit.lp(-1, -2));
        }
        if (d.deliveryQueryOk && d.sharedHandover) {
            card.addView(a.kit.kv("تحویل‌شده", Money.fa(String.valueOf(r.l("deliveredDocs")))
                    + " • " + Money.compactRial(r.bd("deliveredAmount")), Theme.SUCCESS), a.kit.lp(-1, -2));
            card.addView(a.kit.kv("باز / نیازمند پیگیری", Money.fa(String.valueOf(r.l("openDocs")))
                    + " • " + Money.compactRial(r.bd("openAmount")), r.l("openDocs") > 0 ? Theme.WARNING : Theme.SUCCESS),
                    a.kit.lp(-1, -2));
        } else if (d.deliveryQueryOk) {
            card.addView(a.kit.hint("وضعیت تحویلِ دستگاه‌های دیگر در دسترس نیست؛ تعداد کل فاکتورها دقیق است اما تحویل‌های باز را نمی‌توان مرکزی تطبیق داد."),
                    a.kit.lp(-1, -2));
        } else {
            card.addView(a.kit.hint("وضعیت تحویل نیز نامشخص است."), a.kit.lp(-1, -2));
        }
        content.addView(card, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(8));
    }

    private void addCloseAction(Data d) {
        LinearLayout card = a.kit.card(d.closed == null ? Theme.GOLD : Theme.SUCCESS);
        if (d.closed != null) {
            long ts = d.closed.optLong("closedAt", 0);
            card.addView(a.kit.text("روز ثبت شده است", 14f, Theme.SUCCESS, true), a.kit.lp(-1, -2));
            card.addView(a.kit.kv("ثبت‌کننده", d.closed.optString("username", "—"), Theme.TEXT), a.kit.lp(-1, -2));
            card.addView(a.kit.kv("زمان ثبت", ts > 0 ? "ساعت " + Money.fa(new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.US).format(new java.util.Date(ts))) : "—", Theme.TEXT),
                    a.kit.lp(-1, -2));
            String note = d.closed.optString("note", "");
            if (!note.isEmpty()) card.addView(a.kit.kv("یادداشت", note, Theme.MUTED), a.kit.lp(-1, -2));
            card.addView(a.kit.hint("ثبت هر اصلاحیه، نسخهٔ تازه‌ای در تاریخچهٔ بستن روز می‌سازد؛ نسخه‌های قبلی حفظ می‌شوند."),
                    a.kit.lp(-1, -2));
        } else {
            card.addView(a.kit.text("تطبیق را بررسی و روز را ثبت کنید", 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
            card.addView(a.kit.hint("وجود اختلاف یا فاکتور تحویل‌نشده مانع ثبت نیست؛ موارد باز در snapshot باقی می‌مانند."),
                    a.kit.lp(-1, -2));
        }
        boolean canClose = d.closeTable && (d.closed == null || d.closeHistoryTable);
        String closeLabel = !d.closeTable ? "ثبت مرکزی در دسترس نیست"
                : d.closed == null ? "☑ تأیید و بستن روز"
                : d.closeHistoryTable ? "⟳ ثبت اصلاحیهٔ بستن روز" : "اصلاحیه تا فعال‌شدن تاریخچه قفل است";
        card.addView(a.kit.btn(closeLabel, v -> { if (canClose) confirmClose(d); }), a.kit.lp(-1, -2));
        if (!d.closeTable) {
            card.addView(a.kit.hint("جدول جانبی قابل نوشتن نیست؛ پس بدون تأیید سرور، روز بسته اعلام نمی‌شود."),
                    a.kit.lp(-1, -2));
        } else if (!d.closeHistoryTable) {
            card.addView(a.kit.hint(d.closed == null
                    ? "تاریخچهٔ اصلاحیه‌ها در سرور فعال نیست؛ بستن اولیه ممکن است، اما ثبت‌های موجود بدون تاریخچه بازنویسی نمی‌شوند."
                    : "تاریخچهٔ حسابرسی در دسترس نیست؛ برای جلوگیری از پاک‌شدن سابقه، اصلاحیه ثبت نمی‌شود."),
                    a.kit.lp(-1, -2));
        }
        content.addView(card, a.kit.lp(-1, -2));
    }

    private void addHistory(Data d) {
        LinearLayout card = a.kit.card(Theme.INFO);
        card.addView(a.kit.sectionHead("تاریخچهٔ بستن روز", null, null), a.kit.lp(-1, -2));
        if (!d.closeHistoryTable) {
            card.addView(a.kit.hint("جدول تاریخچه در سرور در دسترس نیست؛ اصلاحیهٔ ثبت‌شده بازنویسی نمی‌شود."),
                    a.kit.lp(-1, -2));
        } else if (d.closeHistory == null || d.closeHistory.isEmpty()) {
            card.addView(a.kit.hint(d.closed == null
                    ? "برای این روز هنوز نسخه‌ای ثبت نشده است."
                    : "این ثبت از نسخهٔ قدیمی است؛ هنگام اولین اصلاحیه، snapshot فعلی هم به تاریخچه افزوده می‌شود."),
                    a.kit.lp(-1, -2));
        } else {
            card.addView(a.kit.hint("نسخه‌های جدیدتر اول نمایش داده می‌شوند؛ لمس هر ردیف، اعداد همان ثبت را باز می‌کند."),
                    a.kit.lp(-1, -2));
            for (JSONObject record : d.closeHistory) {
                if (record == null) continue;
                final JSONObject selected = record;
                JSONObject snap = historySnapshot(record);
                String action = historyAction(record.optString("action", ""));
                String user = record.optString("username", "—");
                String details = user + " • " + historyTime(record.optLong("closedAt", 0));
                String totals = "فروش " + snapshotAmount(snap, "salesAvailable", "sales")
                        + " • دریافت " + snapshotAmount(snap, "receiptsAvailable", "receipts")
                        + " • پرداخت " + snapshotAmount(snap, "paymentsAvailable", "payments");
                String note = record.optString("note", "").trim();
                if (!note.isEmpty()) totals += " • " + note;
                card.addView(a.kit.personRow(action, details, totals, "جزئیات", Theme.INFO,
                        v -> showHistory(selected)), a.kit.lp(-1, -2));
                card.addView(a.kit.gap(5));
            }
        }
        content.addView(card, a.kit.lp(-1, -2));
    }

    private String historyAction(String action) {
        if ("close".equalsIgnoreCase(action)) return "بستن اولیه";
        if ("legacy".equalsIgnoreCase(action)) return "snapshot پیشین";
        return "اصلاحیهٔ بستن روز";
    }

    private String historyTime(long millis) {
        if (millis <= 0) return "زمان نامشخص";
        try {
            java.util.Date d = new java.util.Date(millis);
            java.text.SimpleDateFormat date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            java.text.SimpleDateFormat time = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
            return Money.fa(Jalali.disp(date.format(d)) + " • " + time.format(d));
        } catch (Exception ignored) {
            return "زمان نامشخص";
        }
    }

    private JSONObject historySnapshot(JSONObject record) {
        try { return new JSONObject(record.optString("snapshot", "{}")); }
        catch (Exception ignored) { return new JSONObject(); }
    }

    private String snapshotAmount(JSONObject snapshot, String availableKey, String amountKey) {
        if (!snapshot.optBoolean(availableKey, false)) return "نامشخص";
        return historicalMoney(snapshot, snapshotDecimal(snapshot, amountKey));
    }

    private static BigDecimal snapshotDecimal(JSONObject snapshot, String key) {
        try {
            String raw = Money.en(snapshot.optString(key, "")).replace("٫", ".").trim();
            return raw.isEmpty() ? BigDecimal.ZERO : new BigDecimal(raw);
        } catch (Exception ignored) {
            return BigDecimal.ZERO;
        }
    }

    /** History is rendered in the unit saved with that snapshot, even if settings later change. */
    private String historicalMoney(JSONObject snapshot, BigDecimal rial) {
        String unit = snapshot.optString("moneyUnit", Money.unitName());
        BigDecimal value = "تومان".equals(unit) ? rial.movePointLeft(1) : rial;
        return Money.compact(value) + " " + unit;
    }

    private void showHistory(JSONObject record) {
        JSONObject snap = historySnapshot(record);
        LinearLayout body = a.kit.v();
        body.setPadding(Theme.dp(16), Theme.dp(12), Theme.dp(16), Theme.dp(12));
        body.addView(a.kit.kv("روز", Money.fa(record.optString("day", day)), Theme.TEXT), a.kit.lp(-1, -2));
        body.addView(a.kit.kv("نوع ثبت", historyAction(record.optString("action", "")), Theme.INFO), a.kit.lp(-1, -2));
        body.addView(a.kit.kv("ثبت‌کننده / زمان", record.optString("username", "—")
                + " • " + historyTime(record.optLong("closedAt", 0)), Theme.TEXT), a.kit.lp(-1, -2));
        String note = record.optString("note", "").trim();
        if (!note.isEmpty()) body.addView(a.kit.kv("یادداشت", note, Theme.MUTED), a.kit.lp(-1, -2));
        body.addView(a.kit.kv("فروش", snapshotAmount(snap, "salesAvailable", "sales")
                + " • " + Money.fa(String.valueOf(snap.optLong("salesDocs", 0))) + " فاکتور", Theme.GOLD), a.kit.lp(-1, -2));
        body.addView(a.kit.kv("دریافت / پرداخت", snapshotAmount(snap, "receiptsAvailable", "receipts")
                + " / " + snapshotAmount(snap, "paymentsAvailable", "payments"), Theme.SUCCESS), a.kit.lp(-1, -2));
        body.addView(a.kit.kv("ماندهٔ فاکتور", snapshotAmount(snap, "salesAvailable", "invoiceRemain"), Theme.WARNING),
                a.kit.lp(-1, -2));
        body.addView(a.kit.kv("برگشتی‌ها", snapshotAmount(snap, "returnsAvailable", "returns")
                + " • " + Money.fa(String.valueOf(snap.optLong("returnCount", 0))) + " سند", Theme.WARNING), a.kit.lp(-1, -2));
        if (snap.optBoolean("deliveryStatusShared", false)) {
            body.addView(a.kit.kv("تحویل فاکتور", Money.fa(String.valueOf(snap.optLong("delivered", 0)))
                    + " تحویل‌شده • " + Money.fa(String.valueOf(snap.optLong("openDeliveries", 0)))
                    + " باز", Theme.VIOLET), a.kit.lp(-1, -2));
        } else if (snap.optBoolean("deliveryQueryAvailable", false)) {
            body.addView(a.kit.hint("وضعیت مرکزی تحویل در snapshot این ثبت موجود نبود."), a.kit.lp(-1, -2));
        } else {
            body.addView(a.kit.kv("وضعیت تحویل", "نامشخص", Theme.WARNING), a.kit.lp(-1, -2));
        }
        addHistoryBreakdown(body, snap, "receipt", "ریز دریافت");
        addHistoryBreakdown(body, snap, "payment", "ریز پرداخت");
        body.addView(a.kit.hint("مقادیر در snapshot همان لحظه ثبت شده‌اند؛ اطلاعات زندهٔ آتیران تغییر نمی‌کند."),
                a.kit.lp(-1, -2));
        a.kit.dialog("جزئیات تاریخچهٔ بستن", a.kit.scrollWrap(body, 520), true).show();
    }

    private void addHistoryBreakdown(LinearLayout body, JSONObject snap, String prefix, String title) {
        if (!snap.optBoolean(prefix + "BreakdownAvailable", false)) {
            body.addView(a.kit.kv(title, "در آن زمان قابل راستی‌آزمایی نبوده", Theme.INFO), a.kit.lp(-1, -2));
            return;
        }
        String value = "نقد " + historicalMoney(snap, snapshotDecimal(snap, prefix + "Cash"))
                + " • کارت " + historicalMoney(snap, snapshotDecimal(snap, prefix + "Card"))
                + " • حواله " + historicalMoney(snap, snapshotDecimal(snap, prefix + "Transfer"))
                + " • چک " + historicalMoney(snap, snapshotDecimal(snap, prefix + "Cheque"))
                + " • اختلاف " + historicalMoney(snap, snapshotDecimal(snap, prefix + "Unexplained"));
        body.addView(a.kit.kv(title, value, Theme.TEXT), a.kit.lp(-1, -2));
    }

    private void confirmClose(final Data d) {
        LinearLayout body = a.kit.v();
        body.setPadding(Theme.dp(16), Theme.dp(14), Theme.dp(16), Theme.dp(14));
        body.addView(a.kit.text("ثبت جمع‌بندی " + Money.fa(day), 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        body.addView(a.kit.hint("فروش " + money(d, "فروش", d.sales.bd("total"))
                + " • دریافت " + money(d, "دریافت‌ها", d.receipts.bd("total"))
                + " • پرداخت " + money(d, "پرداخت‌ها", d.payments.bd("total"))), a.kit.lp(-1, -2));
        if (!d.notes.isEmpty()) body.addView(a.kit.hint("یک یا چند دفتر در دسترس نیست؛ snapshot وضعیت نامشخص را هم ثبت می‌کند."),
                a.kit.lp(-1, -2));
        Row deliveries = d.deliveries == null ? new Row() : d.deliveries;
        if (d.deliveryQueryOk && d.sharedHandover && deliveries.l("openDocs") > 0)
            body.addView(a.kit.kv("هشدار تحویل", Money.fa(String.valueOf(deliveries.l("openDocs")))
                    + " فاکتور هنوز باز است.", Theme.WARNING), a.kit.lp(-1, -2));
        body.addView(a.kit.text("یادداشت بستن (اختیاری)", 12f, Theme.MUTED, true), a.kit.lp(-1, -2));
        final EditText note = a.kit.edit("یادداشت برای مدیر بعدی…", "");
        body.addView(note, a.kit.lp(-1, -2));
        final AlertDialog[] box = new AlertDialog[1];
        body.addView(a.kit.btnGold("ثبت بستن روز", v -> {
            final String closedDay = day;
            JSONObject snapshot = snapshot(d);
            String who = AtiranAuth.sessionName(a);
            if (who.isEmpty()) who = AtiranAuth.sessionUser(a);
            if (who.isEmpty()) who = "مدیر";
            final String username = who;
            final String memo = note.getText().toString().trim();
            box[0].dismiss();
            a.repo.run(c -> CloseoutDb.close(c, closedDay, username, memo, snapshot), new Repo.Cb<Boolean>() {
                @Override public void ok(Boolean saved) {
                    a.kit.toast(Boolean.TRUE.equals(saved) ? "بستن روز در سرور ثبت شد" : "ثبت سروری انجام نشد؛ روز بسته اعلام نشد");
                    load();
                }
                @Override public void fail(String faError) {
                    a.kit.toast("ثبت بستن روز انجام نشد: " + faError);
                }
            });
        }), a.kit.lp(-1, -2));
        box[0] = a.kit.dialog("تأیید بستن روز", a.kit.scrollWrap(body, 420), true);
        box[0].show();
    }

    private static BigDecimal amountOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String money(Data d, String source, BigDecimal value) {
        return d.notes.containsKey(source) ? "نامشخص" : Money.compactRial(value == null ? BigDecimal.ZERO : value);
    }

    private String count(Data d, String source, long value) {
        return d.notes.containsKey(source) ? "نامشخص" : Money.fa(String.valueOf(value));
    }

    private String composition(Data d, String source, Row row) {
        if (d.notes.containsKey(source)) return "اطلاعات در دسترس نیست";
        return "نقد " + Money.compactRial(row.bd("cash"))
                + " • کارت " + Money.compactRial(row.bd("pos"))
                + " • حواله " + Money.compactRial(row.bd("havaleh"))
                + " • چک " + Money.compactRial(row.bd("cheque"));
    }

    private MoneyBreakdown breakdown(Data d, String source, Row row) {
        boolean available = !d.notes.containsKey(source) && row.l("breakdownAvailable") == 1;
        return MoneyBreakdown.calculate(available, row.bd("total"), row.bd("cash"), row.bd("pos"),
                row.bd("havaleh"), row.bd("cheque"));
    }

    private String breakdownStatus(Data d, String source, Row row) {
        if (d.notes.containsKey(source)) return "دفتر در دسترس نیست؛ تفکیک نامشخص است";
        MoneyBreakdown b = breakdown(d, source, row);
        if (!b.available) return "ستون‌های لازم برای تفکیک کامل در دسترس نیستند";
        if (b.matches()) return "جمع اجزا با مبلغ قبض سازگار است";
        String amount = Money.compactRial(b.unexplainedExact.abs());
        return b.unexplainedExact.signum() > 0 ? "مبلغ قبض بیشتر از اجزا: " + amount
                : "مجموع اجزا بیشتر از قبض: " + amount;
    }

    private int breakdownAccent(Data d, String source, Row row) {
        if (d.notes.containsKey(source)) return Theme.INFO;
        MoneyBreakdown b = breakdown(d, source, row);
        return !b.available ? Theme.INFO : b.matches() ? Theme.SUCCESS : Theme.WARNING;
    }

    private void putBreakdownSnapshot(JSONObject out, Data d, String key, String source, Row row) {
        MoneyBreakdown b = breakdown(d, source, row);
        try {
            out.put(key + "BreakdownAvailable", b.available);
            if (!b.available) return;
            out.put(key + "Cash", row.bd("cash"));
            out.put(key + "Card", row.bd("pos"));
            out.put(key + "Transfer", row.bd("havaleh"));
            out.put(key + "Cheque", row.bd("cheque"));
            out.put(key + "Components", b.componentTotalExact);
            out.put(key + "Unexplained", b.unexplainedExact);
        } catch (Exception ignored) { Diag.ignored("CloseoutScreen:554", ignored); }
    }

    private JSONObject snapshot(Data d) {
        JSONObject o = new JSONObject();
        try {
            o.put("day", day);
            o.put("salesAvailable", !d.notes.containsKey("فروش"));
            o.put("receiptsAvailable", !d.notes.containsKey("دریافت‌ها"));
            o.put("paymentsAvailable", !d.notes.containsKey("پرداخت‌ها"));
            o.put("returnsAvailable", !d.notes.containsKey("اسناد برگشتی"));
            o.put("incomingChecksAvailable", !d.notes.containsKey("چک‌های دریافتیِ ثبت‌شده در روز"));
            o.put("outgoingChecksAvailable", !d.notes.containsKey("چک‌های پرداختیِ ثبت‌شده در روز"));
            o.put("deliveryQueryAvailable", d.deliveryQueryOk);
            o.put("sales", d.sales.bd("total"));
            o.put("salesDocs", d.sales.l("docs"));
            o.put("invoicePaid", d.sales.bd("paid"));
            o.put("invoiceRemain", d.sales.bd("remain"));
            o.put("receipts", d.receipts.bd("total"));
            o.put("receiptCount", d.receipts.l("count"));
            o.put("payments", d.payments.bd("total"));
            o.put("paymentCount", d.payments.l("count"));
            putBreakdownSnapshot(o, d, "receipt", "دریافت‌ها", d.receipts);
            putBreakdownSnapshot(o, d, "payment", "پرداخت‌ها", d.payments);
            o.put("receivedCheques", sum(d.incomingChecks));
            o.put("receivedChequeCount", d.incomingChecks.size());
            o.put("paidCheques", sum(d.outgoingChecks));
            o.put("paidChequeCount", d.outgoingChecks.size());
            long returnCount = 0;
            BigDecimal returnAmount = BigDecimal.ZERO;
            for (Row r : d.returns) { returnCount += r.l("docs"); returnAmount = returnAmount.add(amountOrZero(r.bd("total"))); }
            o.put("returns", returnAmount);
            o.put("returnCount", returnCount);
            Row del = d.deliveries == null ? new Row() : d.deliveries;
            o.put("deliveryTotal", del.l("totalDocs"));
            o.put("deliveryAmount", del.bd("totalAmount"));
            o.put("deliveryStatusShared", d.sharedHandover && d.deliveryQueryOk);
            if (d.deliveryQueryOk && d.sharedHandover) {
                o.put("delivered", del.l("deliveredDocs"));
                o.put("openDeliveries", del.l("openDocs"));
                o.put("openDeliveryAmount", del.bd("openAmount"));
            }
            o.put("moneyUnit", Money.unitName());
        } catch (Exception ignored) { Diag.ignored("CloseoutScreen:597", ignored); }
        return o;
    }

    private static BigDecimal sum(List<Row> rows) {
        BigDecimal total = BigDecimal.ZERO;
        if (rows != null) for (Row r : rows) total = total.add(amountOrZero(r.bd("amount")));
        return total;
    }
}
