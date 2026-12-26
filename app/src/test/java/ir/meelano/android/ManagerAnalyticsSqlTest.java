package ir.meelano.android;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class ManagerAnalyticsSqlTest {
    @Test public void softDeleteStatusPredicateHasBalancedParentheses() {
        Set<String> columns = new HashSet<>(Arrays.asList("Status"));
        String condition = ManagerAnalytics.softDeleteCondition(columns, "x");

        assertFalse(condition.isEmpty());
        assertBalanced(condition);
    }

    @Test public void softDeleteStatusAndFlagsPredicatesHaveBalancedParentheses() {
        Set<String> columns = new HashSet<>(Arrays.asList("Deleted", "Status", "Cancel"));
        String condition = ManagerAnalytics.softDeleteCondition(columns, "x");

        assertFalse(condition.isEmpty());
        assertBalanced(condition);
    }

    private static void assertBalanced(String sql) {
        int depth = 0;
        boolean quoted = false;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (ch == '\'') {
                if (quoted && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                quoted = !quoted;
                continue;
            }
            if (quoted) continue;
            if (ch == '(') depth++;
            else if (ch == ')') {
                depth--;
                if (depth < 0) throw new AssertionError("Unexpected closing parenthesis in: " + sql);
            }
        }
        assertFalse("Unterminated SQL string literal: " + sql, quoted);
        assertEquals("Unbalanced SQL predicate: " + sql, 0, depth);
    }
}
