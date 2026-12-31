package ir.meelano.manager.screens;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import ir.meelano.manager.MainActivity;
import ir.meelano.manager.core.AtiranSchema;
import ir.meelano.manager.core.Jalali;
import ir.meelano.manager.core.MasterQueries;
import ir.meelano.manager.core.Money;
import ir.meelano.manager.core.PersianText;
import ir.meelano.manager.core.ProductStockStatus;
import ir.meelano.manager.data.Meta;
import ir.meelano.manager.data.Repo;
import ir.meelano.manager.data.Row;
import ir.meelano.manager.ui.Charts;
import ir.meelano.manager.ui.Kit;
import ir.meelano.manager.ui.Theme;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * پروندهٔ کالا: مشخصات، موجودی، نمودار و حرکت‌های اخیرِ کاردکس. هر حرکت را می‌توان باز کرد و اگر
 * حرکت مربوط به فاکتور فروش یا خرید باشد، همان فاکتور نمایش داده می‌شود.
 */
public class ProductFileScreen extends Screen {
    private static String pendingShka;

    /** Opens the file of one product (called from the product list). */
    public static void open(MainActivity a, String shka) {
        pendingShka = shka;
        a.nav("product_file");
    }

    public ProductFileScreen(MainActivity a) {
        super(a);
    }

    @Override
    public String id() { return "product_file"; }

    @Override
    public String title() { return "پرونده کالا"; }

    @Override
    public String glyph() { return "▦"; }

    @Override
    public int accent() { return Theme.VIOLET; }

    private static final class Data {
        Row head;
        List<Row> kardex = new ArrayList<>();
        Map<String, String> notes = new LinkedHashMap<>();
    }

    /** Visible way back to the screen the file was opened from (no hidden gesture needed). */
    private void addBack(LinearLayout content) {
        content.addView(a.kit.btnGhost("‹ بازگشت", Theme.VIOLET, v -> a.onBackPressed()), a.kit.lp(-2, -2));
        content.addView(a.kit.gap(6));
    }

    @Override
    public void render(final LinearLayout content) {
        content.removeAllViews();
        addBack(content);
        final String shka = pendingShka;
        if (shka == null || shka.trim().isEmpty()) {
            content.addView(a.kit.empty("کالایی انتخاب نشده", "از فهرست کالاها یک کالا را باز کنید"), a.kit.lp(-1, -2));
            return;
        }
        content.addView(a.kit.loading("در حال دریافت پروندهٔ کالا…"), a.kit.lp(-1, -2));
        a.repo.run(c -> {
            Meta m = new Meta(c);
            Data d = new Data();
            d.head = Repo.one(c, MasterQueries.productHeader(m, shka));
            d.kardex = soft(d.notes, "گردش", () -> Repo.exec(c, MasterQueries.productKardex(m, shka, 500)));
            if (d.kardex == null) d.kardex = new ArrayList<>();
            if (d.head == null) throw new Exception("کالا یافت نشد");
            return d;
        }, new Repo.Cb<Data>() {
            @Override
            public void ok(Data d) {
                build(content, d);
            }

            @Override
            public void fail(String faError) {
                content.removeAllViews();
                addBack(content);
                content.addView(a.kit.error(faError, () -> render(content)), a.kit.lp(-1, -2));
            }
        });
    }

    private void build(LinearLayout content, Data d) {
        content.removeAllViews();
        addBack(content);
        Row h = d.head;
        String name = PersianText.cleanDisplayLabel(h.s("naka"));
        if (name.isEmpty()) name = "کالا";
        String group = PersianText.cleanGroupLabel(h.s("groupName"));
        String code = PersianText.cleanDisplayLabel(h.s("StuffCode"));
        if (code.isEmpty()) code = PersianText.cleanDisplayLabel(h.s("coka"));
        if (code.isEmpty()) code = h.s("shka");
        String heroSub = (group.isEmpty() ? "" : group + "  •  ")
                + "کد کالا " + Money.ltrIsolate(Money.fa(code));
        content.addView(a.kit.hero(glyph(), name, heroSub, accent()), a.kit.lp(-1, -2));

        boolean stockKnown = h.has("mojkavah");
        BigDecimal stock = h.bd("mojkavah");
        if (stock == null) stock = BigDecimal.ZERO;
        BigDecimal packSize = h.has("mohvah") ? h.bd("mohvah") : BigDecimal.ONE;
        if (packSize == null) packSize = BigDecimal.ONE;
        BigDecimal loose = h.bd("mojkajoz");
        if (loose == null) loose = BigDecimal.ZERO;
        BigDecimal pieces = stockKnown ? stock.multiply(packSize).add(loose) : BigDecimal.ZERO;
        ProductStockStatus.Band stockBand = ProductStockStatus.classify(stockKnown, stock, pieces,
                h.bd("reopoint"), BigDecimal.valueOf(AtiranSchema.LOW_STOCK_VAH));
        LinearLayout badges = a.kit.h();
        badges.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        badges.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        badges.addView(a.kit.stockChip(ProductStockStatus.label(stockBand), stockTone(stockBand)), a.kit.lp(-2, -2));
        if (h.i("activeKnown") != 0) {
            badges.addView(a.kit.space(6));
            boolean active = ProductStockStatus.isActive(h.s("active"));
            badges.addView(a.kit.stockChip(active ? "فعال" : "غیرفعال", active ? Theme.SUCCESS : Theme.MUTED), a.kit.lp(-2, -2));
        }
        content.addView(badges, a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));

        // ---- movement totals (counting units) ----
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (Row r : d.kardex) {
            BigDecimal quantity = r.bd("qty");
            if (quantity == null) quantity = BigDecimal.ZERO;
            quantity = quantity.abs();
            if (r.l("outFlag") == 1) out = out.add(quantity);
            else in = in.add(quantity);
        }
        String unit = PersianText.cleanDisplayLabel(h.s("vahsanj"));
        String stockText = stockKnown ? Money.qtyText(stock) : "نامشخص";
        if (stockKnown && loose.abs().compareTo(new BigDecimal("0.000001")) > 0)
            stockText += " + " + Money.qtyText(loose) + " عدد";
        List<Kit.Kpi> kpis = new ArrayList<>();
        Kit.Kpi currentStock = new Kit.Kpi("موجودی کنونی", stockText, unit, Theme.VIOLET);
        currentStock.fullValue = stockText;
        kpis.add(currentStock);
        String unitCaption = unit.isEmpty() ? "" : "واحد " + unit;
        kpis.add(new Kit.Kpi("ورود اخیر", Money.qtyText(in), unitCaption, Theme.SUCCESS));
        kpis.add(new Kit.Kpi("خروج اخیر", Money.qtyText(out), unitCaption, Theme.DANGER));
        kpis.add(new Kit.Kpi("تعداد حرکت", Money.num(d.kardex.size()), "ردیف", Theme.INFO));
        content.addView(a.kit.kpiGrid(kpis, 2), a.kit.lp(-1, -2));
        content.addView(a.kit.hint("جمع ورود و خروج و نمودار بر پایهٔ " + Money.num(d.kardex.size())
                + " ردیف گردش دریافت‌شده است؛ درخواست حداکثر ۵۰۰ حرکت اخیر را می‌خواند و این عدد، سندهای یکتا یا کل تاریخچه نیست."),
                a.kit.lp(-1, -2));
        content.addView(a.kit.gap(10));

        // ---- specification card ----
        LinearLayout spec = a.kit.card(Theme.VIOLET);
        spec.addView(a.kit.text("مشخصات کالا", 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        if (!code.isEmpty()) spec.addView(a.kit.kv("کد کالا", Money.ltrIsolate(Money.fa(code)), Theme.TEXT), a.kit.lp(-1, -2));
        if (!unit.isEmpty()) spec.addView(a.kit.kv("واحد", unit, Theme.TEXT), a.kit.lp(-1, -2));
        if (h.has("mojkajoz") && loose.abs().compareTo(new BigDecimal("0.0005")) > 0)
            spec.addView(a.kit.kv("موجودی جزء", Money.qtyText(loose), Theme.TEXT), a.kit.lp(-1, -2));
        BigDecimal reorderPoint = h.bd("reopoint");
        if (reorderPoint != null && reorderPoint.abs().compareTo(new BigDecimal("0.0005")) > 0)
            spec.addView(a.kit.kv("نقطه سفارش", Money.qtyText(reorderPoint), Theme.WARNING), a.kit.lp(-1, -2));
        BigDecimal buy = h.has("buy_price") ? h.bd("buy_price")
                : (h.has("pure_buy_price") ? h.bd("pure_buy_price") : BigDecimal.ZERO);
        if (buy != null && buy.signum() > 0)
            spec.addView(a.kit.kv("قیمت خرید", Money.rialText(buy), Theme.TEXT), a.kit.lp(-1, -2));
        if (h.i("saleKnown") != 0) {
            BigDecimal salePrice = h.bd("FinalSalePrice");
            if (salePrice != null && salePrice.signum() > 0)
                spec.addView(a.kit.kv("قیمت فروش", Money.rialText(salePrice), Theme.GOLD_SOFT), a.kit.lp(-1, -2));
            else spec.addView(a.kit.kv("هشدار قیمت", "قیمت فروش ثبت نشده", Theme.WARNING), a.kit.lp(-1, -2));
        }
        if (h.has("sharh") && !h.s("sharh").isEmpty())
            spec.addView(a.kit.kv("شرح", h.s("sharh"), Theme.MUTED), a.kit.lp(-1, -2));
        a.kit.addCard(content, spec);

        if (d.kardex.isEmpty()) {
            content.addView(a.kit.empty("گردشی برای این کالا ثبت نشده", "کاردکس خالی است یا دسترسی به دفتر انبار وجود ندارد"),
                    a.kit.lp(-1, -2));
            renderNotes(content, d.notes);
            return;
        }

        // ---- running net movement over time (oldest first) ----
        List<Row> asc = new ArrayList<>(d.kardex);
        java.util.Collections.reverse(asc);
        List<Charts.Point> run = new ArrayList<>();
        List<BigDecimal> exactRun = new ArrayList<>();
        BigDecimal acc = BigDecimal.ZERO;
        for (Row r : asc) {
            BigDecimal quantity = r.bd("qty");
            if (quantity == null) quantity = BigDecimal.ZERO;
            quantity = quantity.abs();
            acc = acc.add(r.l("outFlag") == 1 ? quantity.negate() : quantity);
            exactRun.add(acc);
            // Canvas geometry still uses doubles, but all accumulation and numeric summaries stay decimal.
            run.add(new Charts.Point(Jalali.shortLabel(r.s("date")), acc));
        }
        LinearLayout ch = a.kit.card(Theme.VIOLET);
        ch.addView(a.kit.text("خالص گردش در حرکت‌های اخیر", 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        ch.addView(a.kit.hint("جمع ورود منهای خروج در ردیف‌های دریافت‌شده؛ ماندهٔ افتتاحیه در نمودار لحاظ نشده است."),
                a.kit.lp(-1, -2));
        Charts.Area area = new Charts.Area(a);
        area.setData(run, Theme.VIOLET, Charts.COMPACT);
        Charts.Point firstMovement = run.get(0);
        Charts.Point lastMovement = run.get(run.size() - 1);
        area.setContentDescription("نمودار تجمعی خالص ورود منهای خروج در حرکت‌های بارگیری‌شده؛ ماندهٔ افتتاحیه منظور نشده است. "
                + "قدیمی‌ترین ردیف " + firstMovement.label + ": "
                + Money.qtyText(exactRun.get(0)) + "؛ جدیدترین ردیف " + lastMovement.label
                + ": " + Money.qtyText(exactRun.get(exactRun.size() - 1))
                + (unit.isEmpty() ? " واحد." : " " + unit + "."));
        area.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        ch.addView(area, a.kit.lp(-1, Theme.dp(190)));
        a.kit.addCard(content, ch);

        // ---- distribution by operation ----
        Map<String, BigDecimal> byOp = new LinkedHashMap<>();
        for (Row r : d.kardex) {
            String operation = PersianText.cleanDisplayLabel(r.s("opLabel"));
            if (operation.isEmpty()) operation = AtiranSchema.actNameFallback(r.s("act"));
            if (operation.isEmpty()) operation = "عملیات";
            BigDecimal quantity = r.bd("qty");
            if (quantity == null) quantity = BigDecimal.ZERO;
            quantity = quantity.abs();
            if (quantity.signum() == 0) continue;
            BigDecimal previous = byOp.get(operation);
            byOp.put(operation, (previous == null ? BigDecimal.ZERO : previous).add(quantity));
        }
        List<Charts.Point> pts = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : byOp.entrySet()) {
            if (entry.getValue().signum() > 0)
                pts.add(new Charts.Point(entry.getKey(), entry.getValue()));
        }
        LinearLayout dc = a.kit.card(Theme.GOLD);
        dc.addView(a.kit.text("سهم مقدار گردش بر اساس عملیات", 14f, Theme.TEXT, true), a.kit.lp(-1, -2));
        Charts.Donut donut = new Charts.Donut(a);
        donut.setData(pts, "مقدار", Money.num(d.kardex.size()) + " حرکت");
        donut.setContentDescription(movementDonutDescription(byOp, d.kardex.size(), unit));
        donut.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        dc.addView(donut, a.kit.lp(-1, -2));
        a.kit.addCard(content, dc);

        // ---- movement list (newest first, tap a movement) ----
        int shown = Math.min(d.kardex.size(), 300);
        String movementRange = "نمایش " + Money.num(shown) + " از " + Money.num(d.kardex.size()) + " حرکتِ دریافت‌شده";
        content.addView(a.kit.sectionHead("کاردکس کالا", null, null), a.kit.lp(-1, -2));
        content.addView(a.kit.hint(movementRange), a.kit.lp(-1, -2));
        content.addView(a.kit.gap(6));
        for (int i = 0; i < shown; i++) {
            final Row r = d.kardex.get(i);
            boolean outFlag = r.l("outFlag") == 1;
            BigDecimal movementQty = r.bd("qty");
            if (movementQty == null) movementQty = BigDecimal.ZERO;
            movementQty = movementQty.abs();
            String opLabel = r.s("opLabel").isEmpty() ? AtiranSchema.actNameFallback(r.s("act")) : r.s("opLabel");
            String mid = (r.s("doc").isEmpty() ? "بدون شماره سند" : "سند " + Money.fa(r.s("doc")))
                    + (r.s("warehouse").isEmpty() ? "" : "  •  انبار " + Money.fa(r.s("warehouse")));
            View row = a.kit.docRow(opLabel, mid, Jalali.shortLabel(r.s("date")),
                    Money.signedQty(outFlag ? movementQty.negate() : movementQty),
                    outFlag ? "خروج" : "ورود", outFlag ? Theme.DANGER : Theme.SUCCESS,
                    v -> openMovement(r));
            LinearLayout.LayoutParams p = a.kit.lp(-1, -2);
            p.setMargins(0, 0, 0, Theme.dp(8));
            content.addView(row, p);
        }
        if (d.kardex.size() > shown)
            content.addView(a.kit.hint("فقط " + Money.num(shown) + " حرکت از " + Money.num(d.kardex.size())
                    + " ردیف دریافت‌شده نمایش داده شد."), a.kit.lp(-1, -2));
        renderNotes(content, d.notes);
    }

    private String movementDonutDescription(Map<String, BigDecimal> amounts, int movementCount, String unit) {
        List<Map.Entry<String, BigDecimal>> sorted = new ArrayList<>(amounts.entrySet());
        java.util.Collections.sort(sorted,
                (left, right) -> right.getValue().compareTo(left.getValue()));
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal> entry : sorted)
            if (entry.getValue().signum() > 0) total = total.add(entry.getValue());
        StringBuilder description = new StringBuilder("دونات سهم مقدار مطلق گردش بر اساس نوع عملیات؛ مقدارها ");
        description.append(unit.isEmpty() ? "بر حسب واحد کالا هستند. " : "بر حسب " + unit + " هستند. ");
        if (sorted.isEmpty()) {
            description.append("مقداری برای ترسیم ثبت نشده است.");
        } else {
            int top = Math.min(7, sorted.size());
            for (int i = 0; i < top; i++) {
                Map.Entry<String, BigDecimal> entry = sorted.get(i);
                if (i > 0) description.append("؛ ");
                description.append(entry.getKey()).append(": ").append(Money.qtyText(entry.getValue()))
                        .append("، ").append(Money.pct(sharePercent(entry.getValue(), total)));
            }
            BigDecimal rest = BigDecimal.ZERO;
            for (int i = top; i < sorted.size(); i++) rest = rest.add(sorted.get(i).getValue());
            if (rest.compareTo(new BigDecimal("0.5")) > 0) {
                if (top > 0) description.append("؛ ");
                description.append("سایر: ").append(Money.qtyText(rest))
                        .append("، ").append(Money.pct(sharePercent(rest, total)));
            }
        }
        description.append(". تعداد ردیف‌های گردش: ").append(Money.num(movementCount)).append(".");
        return description.toString();
    }

    private static BigDecimal sharePercent(BigDecimal part, BigDecimal total) {
        if (part == null || total == null || total.signum() <= 0) return BigDecimal.ZERO;
        return part.multiply(BigDecimal.valueOf(100))
                .divide(total, 6, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private int stockTone(ProductStockStatus.Band band) {
        switch (band) {
            case NEGATIVE:
            case OUT: return Theme.DANGER;
            case REORDER: return Theme.INFO;
            case LOW: return Theme.WARNING;
            case NORMAL: return Theme.SUCCESS;
            case UNKNOWN:
            default: return Theme.MUTED;
        }
    }

    /** Sales and purchase acts link to their invoice; the rest show the document number only. */
    private static String invoiceScreenFor(int act) {
        if (act == 20 || act == 22) return "sales";
        if (act == 11) return "buy";
        return null;
    }

    private int movementSheetMaxDp() {
        android.util.DisplayMetrics metrics = a.getResources().getDisplayMetrics();
        float density = metrics.density > 0 ? metrics.density : 1f;
        int screenHeightDp = Math.round(metrics.heightPixels / density);
        return Math.max(160, Math.min(480, Math.round(screenHeightDp * 0.62f)));
    }

    private void openMovement(final Row r) {
        String opLabel = r.s("opLabel").isEmpty() ? AtiranSchema.actNameFallback(r.s("act")) : r.s("opLabel");
        boolean outFlag = r.l("outFlag") == 1;
        BigDecimal q = r.bd("qty");
        q = q == null ? BigDecimal.ZERO : q.abs();
        int accent = outFlag ? Theme.DANGER : Theme.SUCCESS;
        LinearLayout body = a.kit.v();

        // header: direction pill, operation name and the document date
        LinearLayout head = a.kit.h();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(a.kit.pill(outFlag ? "خروج از انبار" : "ورود به انبار", accent), a.kit.lp(-2, -2));
        head.addView(a.kit.space(8));
        head.addView(a.kit.text(opLabel, 15f, Theme.TEXT, true), a.kit.wlp(1f));
        body.addView(head, a.kit.lp(-1, -2));
        body.addView(a.kit.text(Jalali.dispFa(r.s("date")), 11.5f, Theme.MUTED, false), a.kit.lp(-1, -2));
        body.addView(a.kit.gap(6));

        // facts — quantity first, then price and the line value it adds up to
        body.addView(a.kit.kv("مقدار", Money.qtyText(q), accent), a.kit.lp(-1, -2));
        BigDecimal price = r.bd("price");
        if (price != null && price.signum() > 0) {
            body.addView(a.kit.kv("فی", Money.rialText(price), Theme.GOLD_SOFT), a.kit.lp(-1, -2));
            body.addView(a.kit.kv("ارزش", Money.rialText(price.multiply(q)), Theme.GOLD_SOFT), a.kit.lp(-1, -2));
        }
        if (!r.s("warehouse").isEmpty())
            body.addView(a.kit.kv("انبار", Money.fa(r.s("warehouse")), Theme.TEXT), a.kit.lp(-1, -2));
        if (!r.s("doc").isEmpty())
            body.addView(a.kit.kv("شماره سند", Money.fa(r.s("doc")), Theme.TEXT), a.kit.lp(-1, -2));
        if (!r.s("descrip").isEmpty()) {
            LinearLayout note = a.kit.card(Theme.MUTED);
            note.addView(a.kit.text("شرح", 10.5f, Theme.MUTED, false), a.kit.lp(-1, -2));
            note.addView(a.kit.text(r.s("descrip"), 12f, Theme.TEXT, false), a.kit.lp(-1, -2));
            body.addView(note, a.kit.lp(-1, -2));
        }

        // actions — the sheet is always dismissible and links to the invoice when there is one
        final String screenId = invoiceScreenFor((int) r.l("act"));
        final String doc = r.s("doc");
        final android.app.AlertDialog[] holder = new android.app.AlertDialog[1];
        if (screenId == null || doc.isEmpty())
            body.addView(a.kit.hint("این حرکت به فاکتور فروش یا خرید مربوط نیست؛ فقط شماره سند ثبت شده است."), a.kit.lp(-1, -2));
        body.addView(a.kit.gap(10), a.kit.lp(-1, -2));
        LinearLayout acts = a.kit.h();
        if (screenId != null && !doc.isEmpty()) {
            acts.addView(a.kit.btn("نمایش فاکتور " + Money.fa(doc), v -> {
                if (holder[0] != null) holder[0].dismiss();
                Screen sc = a.screen(screenId);
                if (sc instanceof TradeScreen) ((TradeScreen) sc).openInvoice(doc);
            }), a.kit.wlp(1f));
            acts.addView(a.kit.space(8));
        }
        acts.addView(a.kit.btn("بستن", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }), a.kit.wlp(1f));
        body.addView(acts, a.kit.lp(-1, -2));

        holder[0] = a.kit.dialog("جزئیات حرکت کالا", a.kit.scrollWrap(body, movementSheetMaxDp()), true);
        holder[0].show();
    }
}
