package ir.meelano.manager.core;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;

/**
 * موتور خالص «پیش‌فاکتور خرید» — بدون Android، بدون شبکه.
 *
 * <p>یک سند خرید برای کالاهایی که هنوز فاکتور خریدشان در سامانه ثبت نشده: قیمت هر قلم
 * محاسبه می‌شود، اختلاف قیمت با قیمت مرجع (آخرین خرید/قیمت سامانه) لحظه‌ای دیده می‌شود،
 * شش نوع تخفیف (از جمله دو تخفیف پله‌ای) به ترتیب حسابداری اعمال می‌شوند و مالیات و عوارض
 * بر مبنای خالصِ پس از تخفیف محاسبه می‌گردد. خروجی همان اعدادی است که نسخهٔ یکپارچهٔ اندروید
 * و کلاینت ویندوز نشان می‌دهند، چون هر سه همین قرارداد محاسباتی را پیاده می‌کنند.</p>
 *
 * <p>قلم هیچ‌جا به دیتابیس میدان نوشته نمی‌شود؛ پیش‌فاکتور یک سند محلیِ برنامه است
 * ({@link PurchasePreinvoiceStore}) و فقط از طریق کاربر به اشتراک گذاشته می‌شود.</p>
 */
public final class PurchasePreinvoice {

    private PurchasePreinvoice() { }

    /** High-precision working context for non-terminating inclusive-tax divisions. */
    private static final MathContext MONEY_CONTEXT = MathContext.DECIMAL128;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    // --------------------------------------------------------------- انواع تخفیف
    /** شش نوع تخفیف رایج نرم‌افزارهای حسابداری؛ دو مورد پله‌ای هستند. */
    public enum DiscType {
        /** درصد روی جمع ردیف (تخفیف نقدی ردیف). */
        ROW_PERCENT("درصد ردیف"),
        /** مبلغ ریالی ثابت به ازای هر واحد. */
        ROW_PER_UNIT("ریالی هر واحد"),
        /** پله‌ای تعداد: «10:5,50:10» یعنی ≥۱۰ → ۵٪ و ≥۵۰ → ۱۰٪. */
        TIERED_QTY("پله‌ای تعداد"),
        /** پله‌ای مبلغ ردیف: پله‌ها بر جمع ناخالص ردیف. */
        TIERED_AMOUNT("پله‌ای مبلغ"),
        /** درصد روی کل فاکتور، به نسبت خالص هر ردیف تقسیم می‌شود. */
        INVOICE_PERCENT("درصد کل فاکتور"),
        /** کد تخفیف فصلی/تبلیغاتی با سقف ریالی روی ردیف. */
        PROMO_PERCENT("کد تخفیف");

        public final String fa;
        DiscType(String fa) { this.fa = fa; }
    }

    /** یک قانون تخفیف روی ردیف (یا کل سند برای INVOICE_PERCENT). */
    public static final class Disc {
        public DiscType type;
        /** Compatibility values; exact* retain the input decimal without converting through double. */
        public double v1;
        public double v2;
        public BigDecimal v1Exact, v2Exact;
        public String spec;

        public Disc(DiscType type, double v1, double v2, String spec) {
            this.type = type; this.v1 = v1; this.v2 = v2;
            this.spec = spec == null ? "" : spec;
        }

        public Disc(DiscType type, BigDecimal v1, BigDecimal v2, String spec) {
            this.type = type;
            setValues(v1, v2);
            this.spec = spec == null ? "" : spec;
        }

        public BigDecimal value1() { return valueOrLegacy(v1Exact, v1); }
        public BigDecimal value2() { return valueOrLegacy(v2Exact, v2); }

        public void setValues(BigDecimal first, BigDecimal second) {
            v1Exact = first == null ? BigDecimal.ZERO : first.stripTrailingZeros();
            v2Exact = second == null ? BigDecimal.ZERO : second.stripTrailingZeros();
            v1 = v1Exact.doubleValue();
            v2 = v2Exact.doubleValue();
        }

        String pack() {
            return type.name() + ":" + num(value1()) + ":" + num(value2()) + ":"
                    + clean(spec).replace(',', '~');
        }

        static Disc unpack(String s) {
            String[] p = s.split(":", 4);
            if (p.length < 3) return null;
            try {
                return new Disc(DiscType.valueOf(p[0]), decimalOrZero(p[1]),
                        decimalOrZero(p[2]), p.length > 3 ? p[3].replace('~', ',') : "");
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /** یک قلم پیش‌فاکتور با همهٔ اجزای حسابداری. */
    public static final class Line {
        public String code = "";
        public String name = "";
        public String unit = "عدد";
        /** Legacy mutable doubles remain for older callers; exact values drive app calculations. */
        public double qty;
        public double price;
        public double refPrice;
        public double taxPct = 10;
        public double dutyPct;
        public BigDecimal qtyExact, priceExact, refPriceExact, taxPctExact, dutyPctExact;
        public final List<Disc> discs = new ArrayList<>();
        public double gross, rowDisc, invDisc, net, taxAmt, dutyAmt, total, diffAmt, diffPct;
        public BigDecimal grossExact, rowDiscExact, invDiscExact, netExact, taxAmtExact,
                dutyAmtExact, totalExact, diffAmtExact, diffPctExact;

        public Line() { }

        public Line(String code, String name, String unit, double qty, double price, double refPrice) {
            this.code = code; this.name = name; this.unit = unit;
            this.qty = qty; this.price = price; this.refPrice = refPrice;
        }

        public Line(String code, String name, String unit, BigDecimal qty, BigDecimal price,
                    BigDecimal refPrice) {
            this.code = code; this.name = name; this.unit = unit;
            setQty(qty); setPrice(price); setRefPrice(refPrice);
        }

        public BigDecimal quantityValue() { return valueOrLegacy(qtyExact, qty); }
        public BigDecimal priceValue() { return valueOrLegacy(priceExact, price); }
        public BigDecimal referencePriceValue() { return valueOrLegacy(refPriceExact, refPrice); }
        public BigDecimal taxPercentValue() { return valueOrLegacy(taxPctExact, taxPct); }
        public BigDecimal dutyPercentValue() { return valueOrLegacy(dutyPctExact, dutyPct); }
        public BigDecimal grossValue() { return valueOrLegacy(grossExact, gross); }
        public BigDecimal rowDiscountValue() { return valueOrLegacy(rowDiscExact, rowDisc); }
        public BigDecimal invoiceDiscountValue() { return valueOrLegacy(invDiscExact, invDisc); }
        public BigDecimal netValue() { return valueOrLegacy(netExact, net); }
        public BigDecimal taxAmountValue() { return valueOrLegacy(taxAmtExact, taxAmt); }
        public BigDecimal dutyAmountValue() { return valueOrLegacy(dutyAmtExact, dutyAmt); }
        public BigDecimal totalValue() { return valueOrLegacy(totalExact, total); }
        public BigDecimal differenceValue() { return valueOrLegacy(diffAmtExact, diffAmt); }
        public BigDecimal differencePercentValue() { return valueOrLegacy(diffPctExact, diffPct); }

        public void setQty(BigDecimal value) { qtyExact = exact(value); qty = qtyExact.doubleValue(); }
        public void setPrice(BigDecimal value) { priceExact = exact(value); price = priceExact.doubleValue(); }
        public void setRefPrice(BigDecimal value) { refPriceExact = exact(value); refPrice = refPriceExact.doubleValue(); }
        public void setTaxPercent(BigDecimal value) { taxPctExact = exact(value); taxPct = taxPctExact.doubleValue(); }
        public void setDutyPercent(BigDecimal value) { dutyPctExact = exact(value); dutyPct = dutyPctExact.doubleValue(); }

        String pack() {
            StringBuilder d = new StringBuilder();
            for (Disc x : discs) { if (d.length() > 0) d.append(','); d.append(x.pack()); }
            return clean(code) + "|" + clean(name) + "|" + clean(unit) + "|" + num(quantityValue()) + "|"
                    + num(priceValue()) + "|" + num(referencePriceValue()) + "|" + num(taxPercentValue())
                    + "|" + num(dutyPercentValue()) + "|" + d;
        }

        static Line unpack(String s) {
            String[] p = s.split("\\|", -1);
            if (p.length < 9) return null;
            Line l = new Line();
            l.code = p[0]; l.name = p[1]; l.unit = p[2].isEmpty() ? "عدد" : p[2];
            l.setQty(decimalOrZero(p[3])); l.setPrice(decimalOrZero(p[4]));
            l.setRefPrice(decimalOrZero(p[5])); l.setTaxPercent(decimalOrZero(p[6]));
            l.setDutyPercent(decimalOrZero(p[7]));
            for (String d : p[8].split(",")) {
                if (d.isEmpty()) continue;
                Disc x = Disc.unpack(d);
                if (x != null) l.discs.add(x);
            }
            return l;
        }
    }

    /** حالت مالیات: افزوده‌شده روی خالص، یا قیمت واحد شامل مالیات. */
    public static final String TAX_ADD = "add";
    public static final String TAX_INCLUSIVE = "incl";
    /** No monetary rounding modes are offered; retained field data is ignored for compatibility. */
    public static final String[] ROUNDINGS = {"none"};

    /** سند پیش‌فاکتور: سربرگ فروشنده/خریدار + اقلام + تنظیمات محاسبه. */
    public static final class Draft {
        public String id = "";
        public String docNo = "";
        public long dateTs = System.currentTimeMillis();
        public int dueDays;
        public String taxMode = TAX_ADD;
        public String rounding = "none";
        public double cashDiscPct;                 // Compatibility view of the final cash discount percent
        public BigDecimal cashDiscPctExact;
        public BigDecimal cashDiscountPercentValue() {
            return valueOrLegacy(cashDiscPctExact, cashDiscPct);
        }
        public void setCashDiscountPercent(BigDecimal value) {
            cashDiscPctExact = exact(value);
            cashDiscPct = cashDiscPctExact.doubleValue();
        }
        public String supplierName = "", supplierCode = "", supplierNatId = "";
        public String supplierPhone = "", supplierAddress = "";
        public String buyerName = "", buyerCode = "";
        public String note = "";
        public String status = "draft";            // draft | sent | approved
        public long savedAt;
        public String savedBy = "";
        public final List<Line> lines = new ArrayList<>();
    }

    /** Exact document totals plus double compatibility views for older callers. */
    public static final class Totals {
        public double goods, rowDisc, invDisc, discSum, discPct, tax, duty, grand, cashDisc, payable, diff;
        public BigDecimal goodsExact, rowDiscExact, invDiscExact, discSumExact, discPctExact,
                taxExact, dutyExact, grandExact, cashDiscExact, payableExact, diffExact;
        public BigDecimal goodsValue() { return valueOrLegacy(goodsExact, goods); }
        public BigDecimal rowDiscountValue() { return valueOrLegacy(rowDiscExact, rowDisc); }
        public BigDecimal invoiceDiscountValue() { return valueOrLegacy(invDiscExact, invDisc); }
        public BigDecimal discountSumValue() { return valueOrLegacy(discSumExact, discSum); }
        public BigDecimal discountPercentValue() { return valueOrLegacy(discPctExact, discPct); }
        public BigDecimal taxValue() { return valueOrLegacy(taxExact, tax); }
        public BigDecimal dutyValue() { return valueOrLegacy(dutyExact, duty); }
        public BigDecimal grandValue() { return valueOrLegacy(grandExact, grand); }
        public BigDecimal cashDiscountValue() { return valueOrLegacy(cashDiscExact, cashDisc); }
        public BigDecimal payableValue() { return valueOrLegacy(payableExact, payable); }
        public BigDecimal differenceValue() { return valueOrLegacy(diffExact, diff); }
    }

    // --------------------------------------------------------------- محاسبه
    /** Legacy API retained for saved drafts; money is never rounded, regardless of old mode flags. */
    @Deprecated
    public static double round(double v, String mode) {
        return v;
    }

    /** درصد پلهٔ برنده: بزرگ‌ترین آستانهٔ ≤ مقدار. */
    static double tierPercent(String spec, double value) {
        return tierPercentExact(spec, BigDecimal.valueOf(value)).doubleValue();
    }

    private static BigDecimal tierPercentExact(String spec, BigDecimal value) {
        BigDecimal best = BigDecimal.ZERO;
        BigDecimal bestAt = BigDecimal.valueOf(-1);
        for (String step : spec.split(",")) {
            String[] kv = step.split(":");
            if (kv.length < 2) continue;
            BigDecimal at = decimalOrZero(kv[0]), pct = decimalOrZero(kv[1]);
            if (value.compareTo(at) >= 0 && at.compareTo(bestAt) >= 0) {
                bestAt = at;
                best = pct;
            }
        }
        return best;
    }

    /** ترتیب ثابت حسابداری بدون توجه به ترتیب ورود کاربر. */
    static int rank(Disc d) {
        switch (d.type) {
            case ROW_PER_UNIT: return 0;
            case TIERED_QTY: return 1;
            case TIERED_AMOUNT: return 2;
            case ROW_PERCENT: return 3;
            default: return 4;
        }
    }

    private static BigDecimal decimal(double value) { return BigDecimal.valueOf(value); }

    private static BigDecimal exact(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.stripTrailingZeros();
    }

    /** Keep full precision unless an older caller has since edited the mutable double projection. */
    private static BigDecimal valueOrLegacy(BigDecimal exactValue, double legacyValue) {
        if (exactValue == null
                || Double.doubleToLongBits(exactValue.doubleValue())
                        != Double.doubleToLongBits(legacyValue)) {
            return decimal(legacyValue);
        }
        return exactValue;
    }

    private static BigDecimal decimalOrZero(String value) {
        try { return new BigDecimal(Money.en(value == null ? "" : value).trim()); }
        catch (RuntimeException invalid) { return BigDecimal.ZERO; }
    }

    private static BigDecimal rate(BigDecimal percent) {
        return percent.max(BigDecimal.ZERO).movePointLeft(2);
    }

    private static String num(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).movePointLeft(2);
    }

    private static final class LineAmounts {
        final BigDecimal gross;
        final BigDecimal rowDiscount;
        final BigDecimal net;
        final BigDecimal difference;
        final BigDecimal differencePercent;
        BigDecimal invoiceDiscount = BigDecimal.ZERO;

        LineAmounts(BigDecimal gross, BigDecimal rowDiscount, BigDecimal net,
                    BigDecimal difference, BigDecimal differencePercent) {
            this.gross = gross;
            this.rowDiscount = rowDiscount;
            this.net = net;
            this.difference = difference;
            this.differencePercent = differencePercent;
        }
    }

    private static BigDecimal rowDiscountExact(Line l, BigDecimal quantity, BigDecimal gross) {
        BigDecimal disc = BigDecimal.ZERO;
        List<Disc> order = new ArrayList<>(l.discs);
        order.sort((x, y) -> Integer.compare(rank(x), rank(y)));
        for (Disc d : order) {
            if (d.type == DiscType.INVOICE_PERCENT) continue;
            if (d.type == DiscType.ROW_PER_UNIT) {
                disc = disc.add(d.value1().multiply(quantity));
            } else if (d.type == DiscType.TIERED_QTY) {
                disc = disc.add(percentOf(gross.subtract(disc), tierPercentExact(d.spec, quantity)));
            } else if (d.type == DiscType.TIERED_AMOUNT) {
                disc = disc.add(percentOf(gross.subtract(disc), tierPercentExact(d.spec, gross)));
            } else if (d.type == DiscType.ROW_PERCENT) {
                disc = disc.add(percentOf(gross.subtract(disc), d.value1()));
            } else if (d.type == DiscType.PROMO_PERCENT) {
                BigDecimal value = percentOf(gross.subtract(disc), d.value1());
                if (d.value2().signum() > 0) value = value.min(d.value2());
                disc = disc.add(value);
            }
        }
        return disc.min(gross);
    }

    public static double rowDiscount(Line l) {
        return rowDiscountAmount(l).doubleValue();
    }

    public static BigDecimal rowDiscountAmount(Line l) {
        BigDecimal quantity = l.quantityValue();
        BigDecimal gross = quantity.multiply(l.priceValue());
        return rowDiscountExact(l, quantity, gross);
    }

    public static BigDecimal invoiceDiscPctExact(Draft d) {
        BigDecimal pct = BigDecimal.ZERO;
        for (Line l : d.lines) for (Disc x : l.discs)
            if (x.type == DiscType.INVOICE_PERCENT) pct = pct.add(x.value1());
        return pct;
    }

    /** درصد «درصد کل فاکتور» سند (جمع انواع INVOICE_PERCENT). */
    public static double invoiceDiscPct(Draft d) {
        return invoiceDiscPctExact(d).doubleValue();
    }

    private static LineAmounts calculateLine(Line l) {
        BigDecimal quantity = l.quantityValue();
        BigDecimal gross = quantity.multiply(l.priceValue());
        BigDecimal rowDiscount = rowDiscountExact(l, quantity, gross);
        BigDecimal net = gross.subtract(rowDiscount);
        BigDecimal reference = quantity.multiply(l.referencePriceValue());
        BigDecimal difference = gross.subtract(reference);
        BigDecimal differencePercent = reference.signum() > 0
                ? difference.divide(reference, MONEY_CONTEXT).movePointRight(2) : BigDecimal.ZERO;
        return new LineAmounts(gross, rowDiscount, net, difference, differencePercent);
    }

    private static void saveLineBase(Line line, LineAmounts amounts) {
        line.grossExact = amounts.gross;
        line.rowDiscExact = amounts.rowDiscount;
        line.netExact = amounts.net;
        line.diffAmtExact = amounts.difference;
        line.diffPctExact = amounts.differencePercent;
        line.gross = amounts.gross.doubleValue();
        line.rowDisc = amounts.rowDiscount.doubleValue();
        line.net = amounts.net.doubleValue();
        line.diffAmt = amounts.difference.doubleValue();
        line.diffPct = amounts.differencePercent.doubleValue();
    }

    private static BigDecimal[] taxDutyAndTotal(BigDecimal net, BigDecimal taxPercent,
                                                 BigDecimal dutyPercent, String taxMode) {
        BigDecimal taxRate = rate(taxPercent);
        BigDecimal dutyRate = rate(dutyPercent);
        if (TAX_INCLUSIVE.equals(taxMode)) {
            BigDecimal base = net.divide(BigDecimal.ONE.add(taxRate), MONEY_CONTEXT);
            BigDecimal tax = net.subtract(base);
            BigDecimal duty = base.multiply(dutyRate);
            return new BigDecimal[]{tax, duty, net.add(duty)};
        }
        BigDecimal tax = net.multiply(taxRate);
        BigDecimal duty = net.multiply(dutyRate);
        return new BigDecimal[]{tax, duty, net.add(tax).add(duty)};
    }

    /** Calculate a row without currency rounding; the legacy mode argument is ignored. */
    public static void computeLine(Line l, String taxMode, String rounding) {
        LineAmounts amounts = calculateLine(l);
        saveLineBase(l, amounts);
        BigDecimal[] totals = taxDutyAndTotal(amounts.net, l.taxPercentValue(),
                l.dutyPercentValue(), taxMode);
        l.taxAmtExact = totals[0];
        l.dutyAmtExact = totals[1];
        l.totalExact = totals[2];
        l.taxAmt = totals[0].doubleValue();
        l.dutyAmt = totals[1].doubleValue();
        l.total = totals[2].doubleValue();
    }

    /** محاسبهٔ کل سند: همهٔ ردیف‌ها + جمع‌ها + تخفیف نقدی پایانی. */
    public static Totals compute(Draft d) {
        Totals totals = new Totals();
        BigDecimal invoicePercent = invoiceDiscPctExact(d);
        BigDecimal goods = BigDecimal.ZERO;
        BigDecimal rowDiscount = BigDecimal.ZERO;
        BigDecimal invoiceDiscount = BigDecimal.ZERO;
        BigDecimal difference = BigDecimal.ZERO;
        BigDecimal taxSum = BigDecimal.ZERO;
        BigDecimal dutySum = BigDecimal.ZERO;
        BigDecimal grand = BigDecimal.ZERO;
        List<LineAmounts> lines = new ArrayList<>();

        for (Line line : d.lines) {
            LineAmounts amounts = calculateLine(line);
            amounts.invoiceDiscount = percentOf(amounts.net, invoicePercent);
            saveLineBase(line, amounts);
            line.invDiscExact = amounts.invoiceDiscount;
            line.invDisc = amounts.invoiceDiscount.doubleValue();
            goods = goods.add(amounts.gross);
            rowDiscount = rowDiscount.add(amounts.rowDiscount);
            invoiceDiscount = invoiceDiscount.add(amounts.invoiceDiscount);
            difference = difference.add(amounts.difference);
            lines.add(amounts);
        }

        BigDecimal invoiceRate = invoicePercent.movePointLeft(2);
        for (int i = 0; i < d.lines.size(); i++) {
            Line line = d.lines.get(i);
            LineAmounts amounts = lines.get(i);
            BigDecimal netAfterInvoice = amounts.net.subtract(amounts.invoiceDiscount);
            BigDecimal[] values;
            if (TAX_INCLUSIVE.equals(d.taxMode)) {
                BigDecimal taxRate = rate(line.taxPercentValue());
                BigDecimal dutyRate = rate(line.dutyPercentValue());
                BigDecimal base = amounts.net.divide(BigDecimal.ONE.add(taxRate), MONEY_CONTEXT);
                BigDecimal baseAfterInvoice = base.multiply(BigDecimal.ONE.subtract(invoiceRate), MONEY_CONTEXT);
                BigDecimal tax = netAfterInvoice.subtract(baseAfterInvoice);
                BigDecimal duty = baseAfterInvoice.multiply(dutyRate);
                values = new BigDecimal[]{tax, duty, netAfterInvoice.add(duty)};
            } else {
                values = taxDutyAndTotal(netAfterInvoice, line.taxPercentValue(),
                        line.dutyPercentValue(), d.taxMode);
            }
            line.taxAmtExact = values[0];
            line.dutyAmtExact = values[1];
            line.totalExact = values[2];
            line.taxAmt = values[0].doubleValue();
            line.dutyAmt = values[1].doubleValue();
            line.total = values[2].doubleValue();
            taxSum = taxSum.add(values[0]);
            dutySum = dutySum.add(values[1]);
            grand = grand.add(values[2]);
        }

        BigDecimal discSum = rowDiscount.add(invoiceDiscount);
        BigDecimal cashDiscount = percentOf(grand,
                d.cashDiscountPercentValue().max(BigDecimal.ZERO));
        BigDecimal discPercent = goods.signum() > 0
                ? discSum.divide(goods, MONEY_CONTEXT).movePointRight(2) : BigDecimal.ZERO;
        BigDecimal payable = grand.subtract(cashDiscount);
        totals.goodsExact = goods;
        totals.rowDiscExact = rowDiscount;
        totals.invDiscExact = invoiceDiscount;
        totals.discSumExact = discSum;
        totals.discPctExact = discPercent;
        totals.taxExact = taxSum;
        totals.dutyExact = dutySum;
        totals.grandExact = grand;
        totals.cashDiscExact = cashDiscount;
        totals.payableExact = payable;
        totals.diffExact = difference;
        totals.goods = goods.doubleValue();
        totals.rowDisc = rowDiscount.doubleValue();
        totals.invDisc = invoiceDiscount.doubleValue();
        totals.discSum = discSum.doubleValue();
        totals.discPct = discPercent.doubleValue();
        totals.tax = taxSum.doubleValue();
        totals.duty = dutySum.doubleValue();
        totals.grand = grand.doubleValue();
        totals.cashDisc = cashDiscount.doubleValue();
        totals.payable = payable.doubleValue();
        totals.diff = difference.doubleValue();
        return totals;
    }

    // --------------------------------------------------------------- بسته‌بندی متنی (بدون JSON)
    static String clean(String s) {
        return s == null ? "" : s.replace('|', '/').replace(';', ',').replace('\n', ' ').replace('\r', ' ');
    }

    /** Store the full decimal representation instead of rounding quantities and rates to two places. */
    static String num(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return String.valueOf(v);
        return java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    static double dbl(String s) {
        try { return Double.parseDouble(s); } catch (RuntimeException e) { return 0; }
    }

    public static String pack(Draft d) {
        StringBuilder sb = new StringBuilder("v1");
        sb.append('|').append(clean(d.id)).append('|').append(clean(d.docNo)).append('|').append(d.dateTs)
          .append('|').append(d.dueDays).append('|').append(clean(d.taxMode)).append('|').append(clean(d.rounding))
          .append('|').append(num(d.cashDiscountPercentValue()))
          .append('|').append(clean(d.supplierName)).append('|').append(clean(d.supplierCode))
          .append('|').append(clean(d.supplierNatId)).append('|').append(clean(d.supplierPhone))
          .append('|').append(clean(d.supplierAddress))
          .append('|').append(clean(d.buyerName)).append('|').append(clean(d.buyerCode))
          .append('|').append(clean(d.note)).append('|').append(clean(d.status))
          .append('|').append(d.savedAt).append('|').append(clean(d.savedBy));
        for (Line l : d.lines) sb.append(';').append(l.pack());
        return sb.toString();
    }

    public static Draft unpack(String s) {
        if (s == null || !s.startsWith("v1|")) return null;
        int linesAt = s.indexOf(';');
        String head = linesAt < 0 ? s : s.substring(0, linesAt);
        String[] p = head.split("\\|", -1);
        if (p.length < 19) return null;
        Draft d = new Draft();
        d.id = p[1]; d.docNo = p[2];
        try { d.dateTs = Long.parseLong(p[3]); } catch (RuntimeException e) { }
        try { d.dueDays = Integer.parseInt(p[4]); } catch (RuntimeException e) { }
        d.taxMode = p[5]; d.rounding = p[6]; d.setCashDiscountPercent(decimalOrZero(p[7]));
        d.supplierName = p[8]; d.supplierCode = p[9]; d.supplierNatId = p[10];
        d.supplierPhone = p[11]; d.supplierAddress = p[12];
        d.buyerName = p[13]; d.buyerCode = p[14];
        d.note = p[15]; d.status = p[16];
        try { d.savedAt = Long.parseLong(p[17]); } catch (RuntimeException e) { }
        d.savedBy = p[18];
        if (linesAt >= 0) for (String ls : s.substring(linesAt + 1).split(";")) {
            if (ls.isEmpty()) continue;
            Line l = Line.unpack(ls);
            if (l != null) d.lines.add(l);
        }
        return d;
    }
}
