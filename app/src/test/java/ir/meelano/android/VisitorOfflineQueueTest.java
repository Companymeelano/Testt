package ir.meelano.android;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class VisitorOfflineQueueTest {
    private JSONObject order(String id) throws Exception {
        return new JSONObject().put("clientUuid", id).put("customerName", "مشتری آزمایشی").put("items", new JSONArray().put(new JSONObject().put("code", "TEST")));
    }

    @Test public void appendThenRemovePreservesSecondOrderAndOriginal() throws Exception {
        JSONObject first = order("first"), second = order("second");
        JSONArray original = new JSONArray().put(first);
        JSONArray appended = VisitorOfflineQueue.append(original, second);
        assertEquals(1, original.length());
        JSONArray left = VisitorOfflineQueue.removeHead(appended, first);
        assertEquals(1, left.length());
        assertEquals("second", left.getJSONObject(0).getString("clientUuid"));
        assertEquals(2, appended.length());
    }

    @Test public void changedHeadNeverRemoved() throws Exception {
        JSONArray queue = new JSONArray().put(order("other"));
        assertThrows(JSONException.class, () -> VisitorOfflineQueue.removeHead(queue, order("expected")));
        assertEquals("other", queue.getJSONObject(0).getString("clientUuid"));
    }

    @Test public void malformedOrNonObjectDataIsNotDiscarded() throws Exception {
        assertThrows(JSONException.class, () -> VisitorOfflineQueue.parse("not json"));
        assertThrows(JSONException.class, () -> VisitorOfflineQueue.parse(""));
        JSONArray queue = new JSONArray().put("broken").put(order("valid"));
        assertThrows(JSONException.class, () -> VisitorOfflineQueue.removeHead(queue, order("valid")));
        assertEquals(2, queue.length());
    }
}
