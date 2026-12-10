package ir.meelano.android;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Pure transformations only. Callers must serialize all read-modify-write operations. */
final class VisitorOfflineQueue {
    private VisitorOfflineQueue() { }

    static JSONArray parse(String raw) throws JSONException {
        if (raw == null || raw.trim().isEmpty()) throw new JSONException("Empty offline queue data");
        return new JSONArray(raw);
    }

    static JSONArray append(JSONArray current, JSONObject item) throws JSONException {
        if (current == null || item == null) throw new JSONException("Missing queue or item");
        JSONArray result = new JSONArray(current.toString());
        result.put(new JSONObject(item.toString()));
        return result;
    }

    static JSONArray removeHead(JSONArray current, JSONObject expected) throws JSONException {
        if (current == null || expected == null || current.length() == 0) throw new JSONException("Missing queue head");
        JSONObject first = current.optJSONObject(0);
        if (first == null || !first.toString().equals(expected.toString())) throw new JSONException("Queue head changed");
        JSONArray result = new JSONArray();
        for (int i = 1; i < current.length(); i++) result.put(current.get(i));
        return result;
    }
}
