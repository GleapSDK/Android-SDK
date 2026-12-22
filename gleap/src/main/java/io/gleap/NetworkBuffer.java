package io.gleap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;

/**
 * Keeps the newest network log entries recorded by the SDK (ring buffer, oldest dropped first) and,
 * separately, the entries attached from outside (e.g. the React Native or Flutter SDK), which each
 * attach call replaces. Reading never clears the buffer. Thread-safe.
 */
public class NetworkBuffer {
    static final int MAX_AMOUNT = 30;
    static final int MAX_ATTACHED_AMOUNT = 100;

    private final ArrayDeque<Networklog> networklogs = new ArrayDeque<>();
    private JSONArray attachedNetworkLogs = new JSONArray();

    public NetworkBuffer() {
    }

    /**
     * The entries recorded by the SDK, oldest first.
     */
    public synchronized Networklog[] getNetworklogs() {
        return networklogs.toArray(new Networklog[0]);
    }

    /**
     * Adds an entry. Once the buffer is full, the oldest entry is dropped.
     */
    public synchronized void addNetworkLog(Networklog networklog) {
        if (networklog == null) {
            return;
        }
        while (networklogs.size() >= MAX_AMOUNT) {
            networklogs.removeFirst();
        }
        networklogs.addLast(networklog);
    }

    /**
     * Replaces the attached network logs. null or an empty array removes them.
     */
    public void attachNetworkLogs(Networklog[] networklogs) {
        JSONArray attached = new JSONArray();
        if (networklogs != null) {
            int start = Math.max(0, networklogs.length - MAX_ATTACHED_AMOUNT);
            for (int i = start; i < networklogs.length; i++) {
                Networklog networklog = networklogs[i];
                if (networklog != null) {
                    attached.put(networklog.toRawJSON());
                }
            }
        }
        setAttachedNetworkLogs(attached);
    }

    /**
     * Replaces the attached network logs with copies of the given entries (objects only).
     */
    void attachNetworkLogs(JSONArray networkLogs) {
        JSONArray attached = new JSONArray();
        if (networkLogs != null) {
            int start = Math.max(0, networkLogs.length() - MAX_ATTACHED_AMOUNT);
            for (int i = start; i < networkLogs.length(); i++) {
                Object entry = networkLogs.opt(i);
                if (entry instanceof JSONObject) {
                    try {
                        attached.put(GleapNetworkLogSanitizer.deepCopy(entry));
                    } catch (Exception ignore) {
                        // Skip entries that cannot be deep-copied.
                    }
                }
            }
        }
        setAttachedNetworkLogs(attached);
    }

    private synchronized void setAttachedNetworkLogs(JSONArray attached) {
        this.attachedNetworkLogs = attached;
    }

    /**
     * The attached entries. Callers must not modify the returned array.
     */
    synchronized JSONArray getAttachedNetworkLogs() {
        return attachedNetworkLogs;
    }

    /**
     * Removes all recorded and attached entries.
     */
    public synchronized void clear() {
        networklogs.clear();
        attachedNetworkLogs = new JSONArray();
    }
}
