package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.sections.SectionModels.SectionKpi;
import ir.meelano.windowsinvoice.sections.SectionModels.SectionReport;
import ir.meelano.windowsinvoice.sections.SectionModels.SectionRequest;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Separate, read-only overview. Each card comes from an existing role-checked report. */
public final class HomeDashboardView extends VBox implements AutoCloseable {
    private final AtiranGateway gateway;
    private final String role;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "home-dashboard"); t.setDaemon(true); return t;
    });
    private final AtomicBoolean loading = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final VBox cards = new VBox(12);
    private final Label status = new Label();
    private final java.util.List<Stage> reportStages = new java.util.ArrayList<>();
    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(60), e -> refresh()));

    private HomeDashboardView(AtiranGateway gateway, String role) {
        this.gateway = gateway;
        this.role = role;
        setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        getStyleClass().add("customer-center-root");
        setPadding(new Insets(24));
        setSpacing(12);
        Label title = new Label("خانه · نمای کلی مدیریت");
        title.getStyleClass().add("customer-title");
        Label subtitle = new Label(gateway.live() ? "اطلاعات گزارش‌های آتیران · فقط‌خواندنی" : "داده‌های نمونه · حالت نمایشی");
        subtitle.getStyleClass().add("customer-caption");
        Button refresh = new Button("تازه‌سازی");
        refresh.getStyleClass().add("secondary-button");
        refresh.setOnAction(e -> refresh());
        ScrollPane scroll = new ScrollPane(cards);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, javafx.scene.layout.Priority.ALWAYS);
        getChildren().addAll(title, subtitle, status, refresh, scroll);
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
        refresh();
    }

    public static Stage open(Window owner, AtiranGateway gateway, String role) {
        Stage stage = new Stage();
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("MEELANO · خانه");
        HomeDashboardView view = new HomeDashboardView(gateway, role);
        javafx.geometry.Rectangle2D screen = javafx.stage.Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(view, Math.min(1000, screen.getWidth()), Math.min(760, screen.getHeight()));
        scene.getStylesheets().add(HomeDashboardView.class.getResource("/styles.css").toExternalForm());
        stage.setScene(scene);
        stage.setOnHidden(e -> view.close());
        stage.show();
        stage.centerOnScreen();
        return stage;
    }

    private void refresh() {
        if (closed.get() || !loading.compareAndSet(false, true)) return;
        status.setText("در حال دریافت گزارش‌ها…");
        String today = PersianDate.today();
        worker.execute(() -> {
            java.util.List<Result> results = new java.util.ArrayList<>();
            try {
                for (SectionRequest request : HomeDashboardData.requests(role, today)) {
                    if (closed.get()) return;
                    try { results.add(new Result(request, gateway.loadSection(request))); }
                    catch (Exception e) { results.add(new Result(request, null)); }
                }
                Platform.runLater(() -> {
                    if (closed.get()) return;
                    cards.getChildren().clear();
                    for (Result result : results) cards.getChildren().add(card(result));
                    if (results.isEmpty()) cards.getChildren().add(new Label("برای این نقش گزارش مدیریتی قابل نمایش نیست."));
                    String time = LocalTime.now(ZoneId.of("Asia/Tehran")).format(DateTimeFormatter.ofPattern("HH:mm"));
                    status.setText("آخرین بررسی: " + today + "، ساعت " + time + " · تازه‌سازی هر ۶۰ ثانیه");
                });
            } finally { loading.set(false); }
        });
    }

    private VBox card(Result result) {
        VBox box = new VBox(8);
        box.getStyleClass().add("customer-pane");
        box.setPadding(new Insets(14));
        String title = WindowsRoleMenus.labelOf(result.request.sectionId());
        if ("due".equals(result.request.variantId())) title = "چک‌های دریافتی با سررسید پیش‌رو";
        else if ("sales_daily".equals(result.request.variantId())) title = "فروش امروز";
        else if (WindowsRoleMenus.CASH.equals(result.request.sectionId())) title = "صندوق امروز";
        else if (WindowsRoleMenus.PROFIT.equals(result.request.sectionId())) title = "سود ناخالص امروز";
        else if (WindowsRoleMenus.STOCK_LEDGER.equals(result.request.sectionId())) title = "هشدار موجودی و سفارش";
        else if (WindowsRoleMenus.PRODUCTION.equals(result.request.sectionId())) title = "تولید امروز";
        Label heading = new Label(title);
        heading.getStyleClass().add("customer-section-title");
        box.getChildren().add(heading);
        Button details = new Button("مشاهده گزارش کامل");
        details.getStyleClass().add("secondary-button");
        details.setOnAction(event -> {
            if (getScene() == null || closed.get()) return;
            SectionRequest request = result.request;
            Stage detail = ManagerSectionView.open(getScene().getWindow(), gateway, request.sectionId(), role,
                    request.variantId(), request.filter().fromJalali(), request.filter().toJalali());
            reportStages.add(detail);
            detail.addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDDEN, e -> reportStages.remove(detail));
        });
        box.getChildren().add(details);
        SectionReport report = result.report;
        if (report == null) {
            box.getChildren().add(new Label("دریافت این گزارش ممکن نشد؛ اتصال یا ساختار آتیران را بررسی کنید."));
            return box;
        }
        FlowPane values = new FlowPane(16, 8);
        for (SectionKpi kpi : report.kpis()) {
            Label value = new Label(kpi.label() + " : " + kpi.value());
            value.getStyleClass().add("customer-summary-value");
            values.getChildren().add(value);
        }
        box.getChildren().add(values);
        if (!report.note().isBlank()) {
            Label note = new Label(report.note());
            note.setWrapText(true);
            note.getStyleClass().add("customer-hint");
            box.getChildren().add(note);
        }
        if (report.truncated()) box.getChildren().add(new Label("نتایج به سقف گزارش رسیده‌اند؛ مجموع ممکن است ناقص باشد."));
        return box;
    }

    private record Result(SectionRequest request, SectionReport report) { }
    @Override public void close() {
        closed.set(true);
        timer.stop();
        for (Stage report : new java.util.ArrayList<>(reportStages)) report.close();
        reportStages.clear();
        worker.shutdownNow();
    }
}
