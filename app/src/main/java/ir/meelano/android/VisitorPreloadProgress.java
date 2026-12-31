package ir.meelano.android;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pure loading-state math for the visitor's one-time post-login preload. */
final class VisitorPreloadProgress {
    static final long WAIT_TIMEOUT_SECONDS = 30L;
    private static final long RUNNING_RAMP_MS = 9000L;
    private static final float MAX_RUNNING_FRACTION = 0.88f;

    static final class Step {
        final String key;
        final String label;
        final String issueLabel;
        final float weight;

        private Step(String key, String label, String issueLabel, float weight) {
            this.key = key;
            this.label = label;
            this.issueLabel = issueLabel;
            this.weight = weight;
        }
    }

    private static final Step[] STEPS = {
            new Step("products", "کالاها", "کالا", 40f),
            new Step("customers", "مشتریان", "مشتری", 35f),
            new Step("dashboard", "خانه و فروش امروز", "خانه", 15f),
            new Step("reports", "گزارش‌ها و پیش‌فاکتورها", "گزارش", 10f)
    };

    private VisitorPreloadProgress() { }

    static Step[] steps() { return STEPS.clone(); }

    static float calculate(Map<String, String> states, Map<String, Long> startedAt, long now) {
        float done = 0f;
        for (Step step : STEPS) {
            String state = states == null ? null : states.get(step.key);
            if (isTerminal(state)) {
                done += step.weight;
            } else if ("run".equals(state)) {
                Long start = startedAt == null ? null : startedAt.get(step.key);
                float fraction = start == null ? 0f
                        : Math.min(MAX_RUNNING_FRACTION, Math.max(0L, now - start) / (float) RUNNING_RAMP_MS);
                done += step.weight * fraction;
            }
        }
        return Math.min(100f, done);
    }

    static boolean isTerminal(String state) {
        return "ok".equals(state) || "fail".equals(state) || "timeout".equals(state);
    }

    /** Converts queued/running steps to a visible terminal state after the bounded wait expires. */
    static List<Step> markPendingAsTimedOut(Map<String, String> states) {
        List<Step> pending = new ArrayList<>();
        if (states == null) return pending;
        for (Step step : STEPS) {
            if (!isTerminal(states.get(step.key))) {
                states.put(step.key, "timeout");
                pending.add(step);
            }
        }
        return pending;
    }
}
