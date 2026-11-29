package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.InvoiceModels.InvoiceDraft;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/** Manual draft handoff only. This screen never submits to the tax authority or an intermediary. */
final class TaxHandoffView {
    private TaxHandoffView() { }
    static Stage open(Window owner, String role, boolean demo, Supplier<InvoiceDraft> source) {
        if (!WindowsRoleMenus.allows(role, WindowsRoleMenus.MOADIAN)) throw new SecurityException();
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("آماده‌سازی دستی اطلاعات مودیان · MEELANO");
        Label title = new Label("آماده‌سازی دستی اطلاعات برای واسط مالیاتی");
        title.getStyleClass().add("page-title");
        Label warning = new Label(TaxDraftExport.NOTICE + "\n" + TaxDraftExport.MISSING);
        warning.setWrapText(true);
        warning.getStyleClass().add("section-note");
        Label details = new Label("فقط پیش‌نویس باز در صفحه ثبت فاکتور خوانده می‌شود؛ فاکتورهای ثبت‌شده و سوابق از آتیران استخراج نمی‌شوند. فایل اکسل حاوی اطلاعات حساس است. برای تغییرات بعدی فاکتور، دوباره «بررسی پیش‌نویس» را بزنید.");
        details.setWrapText(true);
        TextArea preview = new TextArea();
        preview.setEditable(false); preview.setWrapText(true);
        preview.setPromptText("در صفحه فاکتور مشتری و ردیف‌ها را وارد کنید، سپس «بررسی پیش‌نویس» را بزنید.");
        VBox.setVgrow(preview, Priority.ALWAYS);
        final List<List<String>>[] snapshot = new List[]{null};
        Button inspect = new Button("بررسی پیش‌نویس");
        Button export = new Button("ذخیره اکسل پیش‌نویس");
        Button reveal = new Button("نمایش فایل ذخیره‌شده");
        export.setDisable(true); reveal.setDisable(true);
        inspect.getStyleClass().add("secondary-button");
        export.getStyleClass().add("primary-button");
        reveal.getStyleClass().add("secondary-button");
        final Path[] lastFile = new Path[1];
        inspect.setOnAction(event -> {
            snapshot[0] = null; export.setDisable(true);
            try {
                List<List<String>> rows = TaxDraftExport.rows(source.get(), demo);
                snapshot[0] = rows;
                StringBuilder text = new StringBuilder();
                for (List<String> row : rows) text.append(String.join("   |   ", row)).append('\n');
                preview.setText(text.toString());
                export.setDisable(false);
            } catch (RuntimeException ex) {
                preview.setText("پیش‌نویس آماده نیست: " + (ex.getMessage() == null ? "اطلاعات را بررسی کنید." : ex.getMessage()));
            }
        });
        export.setOnAction(event -> {
            if (snapshot[0] == null) return;
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.initOwner(stage); confirm.setTitle("اطلاعات محرمانه");
            confirm.setHeaderText("فایل ناقص و ثبت‌نشده، حاوی اطلاعات مشتری و کالا است.");
            confirm.setContentText("این خروجی به هیچ سامانه‌ای ارسال نمی‌شود و نیازمند بررسی و تکمیل دستی توسط مسئول مالی است. ادامه می‌دهید؟");
            if (confirm.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;
            FileChooser chooser = new FileChooser(); chooser.setTitle("ذخیره پیش‌نویس اکسل");
            chooser.setInitialFileName("meelano-tax-draft.xlsx");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
            File target = chooser.showSaveDialog(stage); if (target == null) return;
            try {
                TaxDraftExport.writeXlsx(target.toPath(), snapshot[0]);
                lastFile[0] = target.toPath(); reveal.setDisable(false);
                Alert success = new Alert(Alert.AlertType.INFORMATION, "فایل پیش‌نویس ذخیره شد؛ ارسال و تأیید مالیاتی انجام نشده است.");
                success.initOwner(stage); success.showAndWait();
            } catch (Exception ex) {
                Alert error = new Alert(Alert.AlertType.ERROR, "ذخیره فایل ممکن نشد. مسیر و دسترسی را بررسی کنید.");
                error.initOwner(stage); error.showAndWait();
            }
        });
        reveal.setOnAction(event -> {
            try { WindowsShareHandoff.reveal(lastFile[0]); }
            catch (Exception ex) { Alert alert = new Alert(Alert.AlertType.WARNING, "باز کردن محل فایل ممکن نشد."); alert.initOwner(stage); alert.showAndWait(); }
        });
        Label footer = new Label("«نمایش فایل» فقط پوشه را باز می‌کند؛ ارسال مستقیم، PDF و تصویر در این بخش هنوز پیاده‌سازی نشده‌اند.");
        footer.setWrapText(true);
        FlowPane actions = new FlowPane(10, 10, inspect, export, reveal);
        VBox root = new VBox(12, title, warning, details, preview, actions, footer);
        root.getStyleClass().add("customer-center-root"); root.setPadding(new Insets(20));
        root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        Scene scene = new Scene(root, 1000, 680);
        scene.getStylesheets().add(TaxHandoffView.class.getResource("/styles.css").toExternalForm());
        stage.setScene(scene); stage.setMinWidth(700); stage.setMinHeight(480); stage.show();
        return stage;
    }
}
