package ir.meelano.windowsinvoice;

import ir.meelano.windowsinvoice.data.WindowsServerDiscovery;
import ir.meelano.windowsinvoice.data.WindowsSqlSettings;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One-time Windows SQL setup: type a server name/IP (or scan the local network), choose the
 * port (1433 by default, or a forwarded port such as 5050), pick a database, then save.
 * The SQL password is stored only in the current Windows account's DPAPI-protected store.
 */
public final class ConnectionSetupDialog {
    private ConnectionSetupDialog() { }

    public static Optional<WindowsSqlSettings.Endpoint> show(Window owner) {
        Stage stage = new Stage();
        stage.initModality(owner == null ? Modality.APPLICATION_MODAL : Modality.WINDOW_MODAL);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("تنظیم اتصال به SQL Server");

        WindowsSqlSettings.Draft draft = WindowsSqlSettings.draft();
        String initialHost = !draft.lanHost.isBlank() ? draft.lanHost : draft.wanHost;
        int initialPort = !draft.lanHost.isBlank() ? draft.lanPort : draft.wanPort;

        TextField host = new TextField(initialHost);
        host.setPromptText("نام سرور یا IP (مثلاً 192.168.1.10 یا 5.120.30.40)");
        TextField port = new TextField(String.valueOf(initialPort > 0 ? initialPort : WindowsSqlSettings.DEFAULT_PORT));
        port.setPromptText("پورت SQL — پیش‌فرض ۱۴۳۳، یا پورت فورواردشده مثل ۵۰۵۰");
        port.setPrefColumnCount(7);
        port.setMinWidth(95);
        port.setPrefWidth(110);
        port.setMaxWidth(140);
        TextField user = new TextField(draft.username);
        user.setPromptText("نام کاربری SQL");
        PasswordField password = new PasswordField();
        password.setPromptText("رمز SQL — فقط یک‌بار روی این کامپیوتر ذخیره می‌شود");
        if (!draft.password.isEmpty()) password.setText(draft.password);
        password.setMinWidth(140);
        password.setPrefWidth(230);
        password.setPromptText("رمز عبور SQL");
        host.setAccessibleText("نام یا آدرس سرور SQL");
        port.setAccessibleText("پورت SQL");
        user.setAccessibleText("نام کاربری SQL");
        password.setAccessibleText("رمز عبور SQL");
        host.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        port.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        user.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        password.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        ChoiceBox<String> route = new ChoiceBox<>(
                FXCollections.observableArrayList("تشخیص خودکار", "سرور داخل شبکه (LAN)", "IP عمومی / خارج شبکه"));
        route.getSelectionModel().select(0);
        route.setAccessibleText("نوع آدرس سرور");

        ObservableList<String> servers = FXCollections.observableArrayList();
        ObservableList<String> databases = FXCollections.observableArrayList();
        ListView<String> serverList = new ListView<>(servers);
        ListView<String> databaseList = new ListView<>(databases);
        serverList.setPrefHeight(90);
        databaseList.setPrefHeight(90);
        serverList.setMinHeight(70);
        databaseList.setMinHeight(70);
        serverList.setAccessibleText("سرورهای یافته‌شده");
        databaseList.setAccessibleText("دیتابیس‌های قابل انتخاب");
        serverList.setPlaceholder(placeholder("در صورت نیاز، شبکه محلی را جست‌وجو کنید."));
        databaseList.setPlaceholder(placeholder("پس از ورود مشخصات SQL، فهرست دیتابیس‌ها را دریافت کنید."));

        Label status = new Label("آماده");
        status.getStyleClass().add("status-label");
        status.setWrapText(true);

        List<WindowsServerDiscovery.Candidate> foundServers = new ArrayList<>();
        List<String> foundDatabases = new ArrayList<>();
        ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "meelano-setup");
            t.setDaemon(true);
            return t;
        });

        Button scan = new Button("جست‌وجوی سرور در شبکهٔ محلی");
        Button list = new Button("اتصال و دریافت دیتابیس‌ها");
        Button save = new Button("آزمون و ذخیرهٔ اتصال");
        Button cancel = new Button("انصراف");

        serverList.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            int index = serverList.getSelectionModel().getSelectedIndex();
            if (index < 0 || index >= foundServers.size()) return;
            WindowsServerDiscovery.Candidate candidate = foundServers.get(index);
            host.setText(candidate.host);
            port.setText(String.valueOf(candidate.port));
            route.getSelectionModel().select(WindowsSqlSettings.isPrivateAddress(candidate.host) ? 1 : 2);
            status.setText("سرور انتخاب شد؛ حالا فهرست دیتابیس‌ها را دریافت کن.");
        });
        databaseList.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            String selected = databaseList.getSelectionModel().getSelectedItem();
            if (selected != null && !selected.isBlank()) status.setText("دیتابیس «" + selected + "» انتخاب شد.");
        });

        scan.setOnAction(e -> {
            scan.setDisable(true);
            status.setText("در حال جست‌وجوی پورت‌های ۱۴۳۳ و ۵۰۵۰ در شبکهٔ محلی…");
            String hostHint = host.getText();
            worker.execute(() -> {
                List<WindowsServerDiscovery.Candidate> result = WindowsServerDiscovery.discover(hostHint);
                Platform.runLater(() -> {
                    scan.setDisable(false);
                    foundServers.clear();
                    servers.clear();
                    foundServers.addAll(result);
                    for (WindowsServerDiscovery.Candidate candidate : result)
                        servers.add(candidate.label + ":" + candidate.port);
                    status.setText(result.isEmpty()
                            ? "سروری روی ۱۴۳۳ یا ۵۰۵۰ پیدا نشد؛ نام یا IP سرور را دستی وارد کن."
                            : result.size() + " سرور پاسخ‌دهنده پیدا شد؛ یکی را انتخاب کن.");
                });
            });
        });

        list.setOnAction(e -> {
            String typedHost = WindowsServerDiscovery.cleanHost(host.getText());
            int typedPort = WindowsServerDiscovery.resolvePort(port.getText(), host.getText());
            String typedUser = user.getText().trim();
            String typedPass = password.getText();
            if (!WindowsSqlSettings.validHost(typedHost) || !WindowsSqlSettings.validPort(typedPort)
                    || typedUser.isEmpty() || typedPass.isEmpty()) {
                status.setText("نام سرور، پورت معتبر بین ۱ تا ۶۵۵۳۵، نام کاربری و رمز SQL را وارد کن.");
                return;
            }
            list.setDisable(true);
            status.setText("در حال آزمون TCP و دریافت فهرست دیتابیس‌ها…");
            worker.execute(() -> {
                List<String> names = WindowsServerDiscovery.listDatabases(typedHost, typedPort, typedUser, typedPass);
                Platform.runLater(() -> {
                    list.setDisable(false);
                    foundDatabases.clear();
                    databases.clear();
                    foundDatabases.addAll(names);
                    databases.addAll(names);
                    if (!draft.database.isBlank() && names.contains(draft.database))
                        databaseList.getSelectionModel().select(draft.database);
                    status.setText(names.isEmpty()
                            ? "دیتابیسی خوانده نشد. اگر پورت ۱۴۳۳ بسته است، پورت فورواردشده (مثل ۵۰۵۰) را وارد کن و دوباره تلاش کن."
                            : names.size() + " دیتابیس پیدا شد؛ یکی را انتخاب کن.");
                });
            });
        });

        final WindowsSqlSettings.Endpoint[] saved = new WindowsSqlSettings.Endpoint[1];
        save.setOnAction(e -> {
            String typedHost = WindowsServerDiscovery.cleanHost(host.getText());
            int typedPort = WindowsServerDiscovery.resolvePort(port.getText(), host.getText());
            String typedUser = user.getText().trim();
            String typedPass = password.getText();
            String picked = databaseList.getSelectionModel().getSelectedItem();
            // Effectively final, so the worker and the UI callback can both capture it.
            final String database = picked == null || picked.isBlank() ? draft.database : picked;
            String chosenRoute = route.getSelectionModel().getSelectedIndex() == 1 ? "lan"
                    : route.getSelectionModel().getSelectedIndex() == 2 ? "wan" : "auto";
            if (!WindowsSqlSettings.validHost(typedHost) || !WindowsSqlSettings.validPort(typedPort)
                    || !WindowsSqlSettings.validDatabase(database) || typedUser.isEmpty() || typedPass.isEmpty()) {
                status.setText("سرور، پورت، دیتابیس، نام کاربری و رمز SQL را کامل وارد کن.");
                return;
            }
            if (!WindowsSqlSettings.isWindows()) {
                status.setText("ذخیرهٔ امن رمز فقط روی ویندوز انجام می‌شود؛ این برنامه را روی ویندوز اجرا کن.");
                return;
            }
            save.setDisable(true);
            status.setText("در حال آزمون دیتابیس انتخاب‌شده و ذخیرهٔ محلی…");
            worker.execute(() -> {
                boolean ok = false;
                try {
                    try (java.sql.Connection ignored = WindowsServerDiscovery.open(
                            typedHost, typedPort, database, typedUser, typedPass)) {
                        ok = true;
                    }
                    if (ok) ok = WindowsSqlSettings.saveVerified(typedHost, typedPort, database,
                            typedUser, typedPass, chosenRoute);
                } catch (Exception ignored) {
                    ok = false;
                }
                final boolean stored = ok;
                Platform.runLater(() -> {
                    save.setDisable(false);
                    if (!stored) {
                        status.setText("اتصال یا ذخیره انجام نشد. پورت را بررسی کن؛ اگر ۱۴۳۳ بسته است،"
                                + " پورت فورواردشده را وارد کن و فهرست دیتابیس‌ها را دوباره دریافت کن.");
                        return;
                    }
                    saved[0] = new WindowsSqlSettings.Endpoint(
                            "wan".equals(chosenRoute) ? "wan"
                                    : WindowsSqlSettings.isPrivateAddress(typedHost) ? "lan" : "wan",
                            typedHost, typedPort, database, typedUser, typedPass);
                    stage.close();
                });
            });
        });

        scan.getStyleClass().add("secondary-button");
        list.getStyleClass().add("secondary-button");
        save.getStyleClass().add("primary-button");
        cancel.getStyleClass().add("secondary-button");
        cancel.setOnAction(e -> stage.close());
        stage.setOnHidden(e -> worker.shutdownNow());

        VBox form = new VBox(12);
        form.getStyleClass().add("connection-form");
        form.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        form.setPadding(new Insets(14, 20, 16, 20));
        form.getChildren().addAll(
                block("۱ · مشخصات سرور", "نام یا IP سرور و پورت را وارد کنید. پورت پیش‌فرض SQL عدد ۱۴۳۳ است.",
                        inputRow(host, "نام یا IP سرور", port, "پورت", false),
                        caption("نوع آدرس برای ذخیره در پروفایل"), route),
                block("۲ · حساب SQL", "رمز در صورت ذخیره اتصال، فقط در حساب همین کاربر ویندوز محافظت می‌شود.",
                        inputRow(user, "نام کاربری SQL", password, "رمز عبور SQL", true)),
                block("۳ · جست‌وجوی شبکه محلی", "اختیاری؛ می‌توانید آدرس سرور را به‌صورت دستی وارد کنید.",
                        scan, serverList),
                block("۴ · انتخاب دیتابیس", "پس از واردکردن مشخصات، فهرست را دریافت و یک دیتابیس انتخاب کنید.",
                        list, databaseList));

        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        scroll.getStyleClass().add("connection-scroll");

        Label heading = new Label("اتصال به سرور آتیران");
        heading.getStyleClass().add("connection-title");
        Label introduction = new Label("مشخصات اتصال SQL را تکمیل کنید؛ سپس اتصال را آزمایش و ذخیره کنید.");
        introduction.setWrapText(true);
        introduction.getStyleClass().add("connection-caption");
        VBox header = new VBox(4, heading, introduction);
        header.setPadding(new Insets(18, 22, 12, 22));
        header.getStyleClass().add("connection-header");

        HBox buttons = new HBox(10, save, cancel);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        VBox footer = new VBox(8, status, buttons);
        footer.setPadding(new Insets(10, 20, 15, 20));
        footer.getStyleClass().add("connection-footer");
        status.setMaxWidth(Double.MAX_VALUE);
        status.setText("آماده · ابتدا مشخصات اتصال و دیتابیس را انتخاب کنید.");

        BorderPane root = new BorderPane();
        root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        root.getStyleClass().add("connection-root");
        root.setTop(header);
        root.setCenter(scroll);
        root.setBottom(footer);
        var screens = owner == null ? List.<Screen>of() : Screen.getScreensForRectangle(
                owner.getX(), owner.getY(), Math.max(1, owner.getWidth()), Math.max(1, owner.getHeight()));
        var bounds = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        Scene scene = new Scene(root, Math.min(740, bounds.getWidth()), Math.min(760, bounds.getHeight()));
        stage.setMinWidth(Math.min(560, bounds.getWidth()));
        stage.setMinHeight(Math.min(430, bounds.getHeight()));
        try {
            scene.getStylesheets().add(ConnectionSetupDialog.class.getResource("/styles.css").toExternalForm());
        } catch (Exception ignored) { }
        stage.setScene(scene);
        stage.showAndWait();
        worker.shutdownNow();
        return Optional.ofNullable(saved[0]);
    }

    private static Label placeholder(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMaxWidth(430);
        label.getStyleClass().add("connection-placeholder");
        return label;
    }

    private static VBox block(String heading, String description, javafx.scene.Node... controls) {
        Label title = new Label(heading);
        title.getStyleClass().add("connection-block-title");
        Label caption = new Label(description);
        caption.setWrapText(true);
        caption.getStyleClass().add("connection-caption");
        VBox section = new VBox(8, title, caption);
        section.getStyleClass().add("connection-block");
        section.getChildren().addAll(controls);
        return section;
    }

    private static Label caption(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("connection-caption");
        label.setWrapText(true);
        return label;
    }

    private static HBox inputRow(TextField first, String firstLabel, TextField second, String secondLabel, boolean equal) {
        VBox firstBox = new VBox(5, caption(firstLabel), first);
        VBox secondBox = new VBox(5, caption(secondLabel), second);
        firstBox.setMinWidth(0);
        secondBox.setMinWidth(equal ? 140 : 95);
        first.setMinWidth(0);
        first.setMaxWidth(Double.MAX_VALUE);
        second.setMaxWidth(Double.MAX_VALUE);
        secondBox.setPrefWidth(equal ? 230 : 110);
        HBox box = new HBox(10, firstBox, secondBox);
        box.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(firstBox, Priority.ALWAYS);
        if (equal) HBox.setHgrow(secondBox, Priority.ALWAYS);
        return box;
    }
}
