package ir.meelano.windowsinvoice;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A local task planner; marking an item done never creates a financial transaction. */
final class PaymentRemindersView extends BorderPane {
    private final PaymentReminders.Store store = new PaymentReminders.Store(PaymentReminders.defaultPath());
    private final TableView<PaymentReminders.Entry> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> filter = new ComboBox<>();
    private final Label summary = new Label();
    private List<PaymentReminders.Entry> all = List.of();

    static Stage open(Window owner, String role) {
        if (!WindowsRoleMenus.allows(role, WindowsRoleMenus.PAYMENT_REMINDERS)) throw new SecurityException();
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("یادآوری پرداخت‌ها · MEELANO");
        PaymentRemindersView view = new PaymentRemindersView();
        Scene scene = new Scene(view, 1160, 740);
        scene.getStylesheets().add(PaymentRemindersView.class.getResource("/styles.css").toExternalForm());
        scene.getRoot().setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        stage.setScene(scene);
        stage.setMinWidth(780);
        stage.setMinHeight(540);
        stage.show();
        view.reload();
        return stage;
    }

    private PaymentRemindersView() {
        getStyleClass().add("customer-center-root");
        setPadding(new Insets(20));
        Label title = new Label("یادآوری پرداخت‌ها");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("دفتر محلی این حساب ویندوز · تیک فقط وضعیت یادآوری را تغییر می‌دهد، نه پرداخت در آتیران");
        subtitle.setWrapText(true);
        subtitle.getStyleClass().add("section-caption");
        summary.getStyleClass().add("section-note");
        search.setPromptText("جست‌وجو در عنوان، طرف حساب و توضیحات");
        HBox.setHgrow(search, Priority.ALWAYS);
        filter.getItems().addAll("همه", "انجام‌نشده", "سررسید گذشته", "امروز", "انجام‌شده");
        filter.setValue("انجام‌نشده");
        search.textProperty().addListener((o, a, b) -> refresh());
        filter.valueProperty().addListener((o, a, b) -> refresh());
        HBox filters = new HBox(10, search, filter);
        filters.setAlignment(Pos.CENTER_RIGHT);
        VBox header = new VBox(9, title, subtitle, summary, filters);
        header.setPadding(new Insets(0, 0, 12, 0));
        setTop(header);
        setupTable();
        setCenter(table);
        Button add = button("یادآوری جدید", "plus", () -> edit(null));
        Button edit = button("ویرایش انتخاب‌شده", "note", () -> {
            PaymentReminders.Entry selected = selected(); if (selected != null) edit(selected);
        });
        Button remove = button("حذف انتخاب‌شده", "trash", this::deleteSelected);
        Button reload = button("بازخوانی", "refresh", this::reload);
        FlowPane actions = new FlowPane(8, 8, add, edit, remove, reload);
        actions.setPadding(new Insets(12, 0, 0, 0));
        setBottom(actions);
    }

    private static Button button(String text, String icon, Runnable action) {
        Button button = new Button(text, IconFactory.icon(icon, 16, javafx.scene.paint.Color.web("#86641c")));
        button.getStyleClass().add("secondary-button");
        button.setOnAction(e -> action.run());
        return button;
    }

    private void setupTable() {
        table.getStyleClass().add("customer-table");
        table.setPlaceholder(new Label("یادآوری مطابق فیلتر پیدا نشد."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        TableColumn<PaymentReminders.Entry, PaymentReminders.Entry> done = new TableColumn<>("انجام شد");
        done.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        done.setCellFactory(c -> new TableCell<>() {
            private final CheckBox check = new CheckBox();
            {
                setAlignment(Pos.CENTER);
                check.setAccessibleText("تغییر وضعیت انجام یادآوری");
                check.setOnAction(event -> {
                    PaymentReminders.Entry item = getItem();
                    if (item == null) return;
                    try { store.save(item.withDone(check.isSelected())); InteractionSounds.play("added"); reload(); }
                    catch (IOException ex) { check.setSelected(item.done()); showError("ذخیره وضعیت انجام نشد", ex.getMessage()); }
                });
            }
            @Override protected void updateItem(PaymentReminders.Entry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setGraphic(null);
                else { check.setSelected(item.done()); setGraphic(check); }
            }
        });
        done.setPrefWidth(90);
        table.getColumns().add(done);
        addColumn("اولویت", e -> e.priority().label, 100);
        addColumn("عنوان", PaymentReminders.Entry::title, 190);
        addColumn("طرف حساب", PaymentReminders.Entry::party, 145);
        addColumn("سررسید شمسی", PaymentReminders.Entry::due, 130);
        addColumn("وضعیت", e -> e.done() ? "انجام‌شده" : e.overdue(PersianDate.today()) ? "سررسید گذشته" : e.due().equals(PersianDate.today()) ? "امروز" : "در انتظار", 125);
        addColumn("کل", e -> money(e.amount()), 125);
        addColumn("باقی‌مانده", e -> money(e.remaining()), 135);
        table.setRowFactory(t -> {
            TableRow<PaymentReminders.Entry> row = new TableRow<>();
            row.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && !row.isEmpty()) edit(row.getItem()); });
            return row;
        });
    }
    private void addColumn(String name, java.util.function.Function<PaymentReminders.Entry, String> value, double width) {
        TableColumn<PaymentReminders.Entry, String> column = new TableColumn<>(name);
        column.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        column.setPrefWidth(width);
        table.getColumns().add(column);
    }
    private static String money(BigDecimal value) { return NumberFormat.getNumberInstance(Locale.US).format(value); }
    private void reload() {
        try { all = store.load(); refresh(); }
        catch (IOException ex) { showError("خواندن دفتر یادآوری ممکن نشد", ex.getMessage()); }
    }
    private void refresh() {
        String today = PersianDate.today();
        long open = all.stream().filter(e -> !e.done()).count();
        long overdue = all.stream().filter(e -> e.overdue(today)).count();
        long dueToday = all.stream().filter(e -> !e.done() && e.due().equals(today)).count();
        BigDecimal remaining = all.stream().filter(e -> !e.done()).map(PaymentReminders.Entry::remaining).reduce(BigDecimal.ZERO, BigDecimal::add);
        summary.setText("باز: " + open + "   ·   سررسید گذشته: " + overdue + "   ·   امروز: " + dueToday + "   ·   جمع باقیمانده باز: " + money(remaining));
        String q = search.getText().strip().toLowerCase(Locale.ROOT);
        String selected = filter.getValue();
        List<PaymentReminders.Entry> visible = new ArrayList<>();
        for (PaymentReminders.Entry item : PaymentReminders.sorted(all)) {
            if (!(item.title() + " " + item.party() + " " + item.note()).toLowerCase(Locale.ROOT).contains(q)) continue;
            if ("انجام‌نشده".equals(selected) && item.done()) continue;
            if ("انجام‌شده".equals(selected) && !item.done()) continue;
            if ("سررسید گذشته".equals(selected) && !item.overdue(today)) continue;
            if ("امروز".equals(selected) && (item.done() || !item.due().equals(today))) continue;
            visible.add(item);
        }
        table.setItems(FXCollections.observableArrayList(visible));
    }
    private PaymentReminders.Entry selected() {
        PaymentReminders.Entry entry = table.getSelectionModel().getSelectedItem();
        if (entry == null) showError("یادآوری انتخاب نشده", "ابتدا یک ردیف را انتخاب کنید.");
        return entry;
    }
    private void deleteSelected() {
        PaymentReminders.Entry entry = selected();
        if (entry == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "یادآوری «" + entry.title() + "» حذف شود؟", ButtonType.CANCEL, ButtonType.OK);
        confirm.initOwner(getScene().getWindow());
        confirm.setTitle("تأیید حذف");
        if (confirm.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;
        try { store.delete(entry.id()); reload(); }
        catch (IOException ex) { showError("حذف انجام نشد", ex.getMessage()); }
    }
    private void edit(PaymentReminders.Entry existing) {
        Dialog<PaymentReminders.Entry> dialog = new Dialog<>();
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle(existing == null ? "یادآوری جدید" : "ویرایش یادآوری");
        DialogPane pane = dialog.getDialogPane();
        pane.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        pane.getStylesheets().add(PaymentRemindersView.class.getResource("/styles.css").toExternalForm());
        ButtonType save = new ButtonType("ذخیره", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(save, ButtonType.CANCEL);
        TextField title = new TextField(existing == null ? "" : existing.title());
        TextField party = new TextField(existing == null ? "" : existing.party());
        TextField due = new TextField(existing == null ? PersianDate.today() : existing.due());
        due.setPromptText("۱۴۰۵/۰۹/۰۱");
        ComboBox<PaymentReminders.Priority> priority = new ComboBox<>(FXCollections.observableArrayList(PaymentReminders.Priority.values()));
        priority.setValue(existing == null ? PaymentReminders.Priority.NORMAL : existing.priority());
        TextField amount = new TextField(existing == null ? "0" : existing.amount().toPlainString());
        TextField paid = new TextField(existing == null ? "0" : existing.paid().toPlainString());
        TextArea note = new TextArea(existing == null ? "" : existing.note());
        note.setPrefRowCount(3);
        note.setWrapText(true);
        GridPane grid = new GridPane(); grid.setHgap(12); grid.setVgap(9); grid.setPadding(new Insets(15));
        grid.addRow(0, new Label("عنوان *"), title);
        grid.addRow(1, new Label("طرف حساب"), party);
        grid.addRow(2, new Label("سررسید شمسی *"), due);
        grid.addRow(3, new Label("اولویت"), priority);
        grid.addRow(4, new Label("مبلغ کل"), amount);
        grid.addRow(5, new Label("مبلغ پرداخت‌شده"), paid);
        grid.addRow(6, new Label("توضیحات"), note);
        Label hint = new Label("مبالغ صرفاً برای پیگیری دستی هستند؛ واحد را در عنوان یا توضیحات مشخص کنید.");
        hint.setWrapText(true);
        grid.add(hint, 0, 7, 2, 1);
        GridPane.setHgrow(title, Priority.ALWAYS);
        pane.setContent(grid);
        final PaymentReminders.Entry[] result = new PaymentReminders.Entry[1];
        pane.lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                result[0] = new PaymentReminders.Entry(existing == null ? PaymentReminders.newId() : existing.id(),
                        title.getText(), party.getText(), PaymentReminders.normalizeDigits(due.getText()), priority.getValue(),
                        PaymentReminders.parseAmount(amount.getText()), PaymentReminders.parseAmount(paid.getText()),
                        existing != null && existing.done(), note.getText());
                store.save(result[0]);
            } catch (IllegalArgumentException | IOException ex) {
                event.consume(); showError("ذخیره یادآوری انجام نشد", ex.getMessage());
            }
        });
        dialog.setResultConverter(b -> b == save ? result[0] : null);
        if (dialog.showAndWait().isPresent()) { InteractionSounds.play("added"); reload(); }
    }
    private void showError(String heading, String detail) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        if (getScene() != null) alert.initOwner(getScene().getWindow());
        alert.setTitle("یادآوری پرداخت‌ها"); alert.setHeaderText(heading);
        alert.setContentText(detail == null ? "لطفاً دوباره تلاش کنید." : detail);
        alert.showAndWait();
    }
}
