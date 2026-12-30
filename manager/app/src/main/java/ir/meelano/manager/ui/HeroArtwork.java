package ir.meelano.manager.ui;

import android.content.Context;
import android.widget.ImageView;

import java.util.HashMap;
import java.util.Map;

/** Loads the transparent hero illustration keyed to a route, tab, or nested report page. */
public final class HeroArtwork {
    private static final Map<String, Integer> CACHE = new HashMap<>();

    private HeroArtwork() { }

    /** Returns null when the route/tab/report-specific drawable is not present. */
    public static ImageView forScreen(Context context, String screenId) {
        if (context == null || screenId == null || screenId.trim().isEmpty()) return null;
        String key = context.getPackageName() + ":art_" + screenId;
        int resource;
        synchronized (CACHE) {
            Integer cached = CACHE.get(key);
            if (cached == null) {
                resource = context.getResources().getIdentifier(
                        "art_" + screenId, "drawable", context.getPackageName());
                CACHE.put(key, resource);
            } else {
                resource = cached;
            }
        }
        if (resource == 0) return null;
        try {
            ImageView image = new ImageView(context);
            image.setImageResource(resource);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
            image.setContentDescription(null);
            return image;
        } catch (Exception ignored) {
            return null;
        }
    }
}
