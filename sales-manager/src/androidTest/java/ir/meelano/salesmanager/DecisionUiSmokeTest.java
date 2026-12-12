package ir.meelano.salesmanager;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic UI smoke only; no SQL connection or real credentials. */
public class DecisionUiSmokeTest {
    private View findText(View view, String expected) {
        if (view instanceof TextView && expected.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View result = findText(group.getChildAt(i), expected);
                if (result != null) return result;
            }
        }
        return null;
    }
    @Test public void debugOrdersScreenShowsRecoveryAndHandlesEmptyJournal() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context app = instrumentation.getTargetContext();
        Intent intent = new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity = (MainActivity) instrumentation.startActivitySync(intent);
        try {
            instrumentation.runOnMainSync(() -> {
                try {
                    Field current = MainActivity.class.getDeclaredField("current"); current.setAccessible(true); current.setInt(activity, 1);
                    Method render = MainActivity.class.getDeclaredMethod("render"); render.setAccessible(true); render.invoke(activity);
                    View recovery = findText(activity.getWindow().getDecorView(), "بررسی درخواست تصمیم آزمایشی حل‌نشده");
                    assertNotNull(recovery); assertTrue(recovery.performClick());
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            boolean found = false;
            for (int i = 0; i < 60; i++) {
                AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
                if (root != null && !root.findAccessibilityNodeInfosByText("درخواست حل‌نشده‌ای در این دستگاه وجود ندارد.").isEmpty()) { found = true; break; }
                SystemClock.sleep(100);
            }
            assertTrue("Expected empty-journal dialog", found);
        } finally { instrumentation.runOnMainSync(activity::finish); }
    }
}
