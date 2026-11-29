package ir.meelano.windowsinvoice;

import javafx.collections.ListChangeListener;
import javafx.event.ActionEvent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.stage.Window;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Optional, short stereo cues. Audio failures never block or change a business operation. */
final class InteractionSounds {
    private static final Path SETTINGS = settingsPath();
    private static volatile boolean enabled = readEnabled();
    private static final ThreadPoolExecutor PLAYER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), runnable -> {
                Thread thread = new Thread(runnable, "meelano-audio");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.DiscardPolicy());
    private static long lastClick;

    private InteractionSounds() { }

    static boolean isEnabled() { return enabled; }

    static void setEnabled(boolean value) {
        enabled = value;
        try {
            Files.createDirectories(SETTINGS.getParent());
            Files.writeString(SETTINGS, value ? "on" : "off");
        } catch (Exception ignored) { /* In-memory setting remains usable. */ }
    }

    private static Path settingsPath() {
        String local = System.getenv("LOCALAPPDATA");
        return local != null && !local.isBlank()
                ? Path.of(local, "MEELANO", "WindowsInvoice", "sound.txt")
                : Path.of(System.getProperty("user.home", "."), ".config", "MEELANO", "WindowsInvoice", "sound.txt");
    }

    private static boolean readEnabled() {
        try { return !"off".equals(Files.readString(SETTINGS).trim()); }
        catch (Exception ignored) { return true; }
    }

    /** Install on all JavaFX windows, including later dialogs; actions also cover keyboard activation. */
    static void install() {
        Window.getWindows().forEach(InteractionSounds::watch);
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) if (change.wasAdded()) change.getAddedSubList().forEach(InteractionSounds::watch);
        });
    }

    private static void watch(Window window) {
        attach(window.getScene());
        window.sceneProperty().addListener((observable, oldScene, newScene) -> attach(newScene));
    }

    private static void attach(Scene scene) {
        if (scene == null || scene.getProperties().putIfAbsent(InteractionSounds.class, Boolean.TRUE) != null) return;
        scene.addEventFilter(ActionEvent.ACTION, event -> {
            if (!(event.getTarget() instanceof ButtonBase button) || button.isDisabled()) return;
            long now = System.nanoTime();
            if (now - lastClick < TimeUnit.MILLISECONDS.toNanos(110)) return;
            lastClick = now;
            play(button.getStyleClass().contains("nav-button") ? "navigation" : "click");
        });
    }

    static void play(String name) {
        if (!enabled) return;
        PLAYER.execute(() -> {
            if (!enabled) return;
            try {
                InputStream resource = InteractionSounds.class.getResourceAsStream("/sounds/" + name + ".wav");
                if (resource == null) return;
                try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(resource))) {
                    Clip clip = AudioSystem.getClip();
                    try {
                        clip.open(audio);
                        clip.addLineListener(event -> {
                            if (event.getType() == LineEvent.Type.STOP) clip.close();
                        });
                        if (enabled) clip.start(); else clip.close();
                    } catch (Exception ex) { clip.close(); }
                }
            } catch (Exception ignored) { /* No sound device is not a functional error. */ }
        });
    }
}
