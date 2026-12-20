package io.gleap;

import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static io.gleap.DateUtil.dateToString;

/**
 * Contains all relevant information gathered in the background.
 */
class GleapBug {
    private static GleapBug instance;
    private NetworkBuffer networkBuffer = new NetworkBuffer();
    //bug specific data
    private APPLICATIONTYPE applicationType = APPLICATIONTYPE.NATIVE;
    private String type = "";
    private Bitmap screenshot;
    private Replay replay;
    private final Object customDataLock = new Object();
    private final Object ticketAttributesLock = new Object();
    private JSONObject ticketAttributes;
    private JSONObject customData;
    private volatile JSONObject data;
    private String spamToken;
    private String outboundId;
    private String[] tags;

    private @Nullable
    PhoneMeta phoneMeta;


    // The events a ticket carries (trackEvent), the newest MAX_CUSTOM_EVENTS like in the JS SDK.
    static final int MAX_CUSTOM_EVENTS = 500;
    private final JSONArray customEventLog = new JSONArray();

    private GleapBug() {
        customData = new JSONObject();
        ticketAttributes = new JSONObject();
        if(60 % GleapConfig.getInstance().getInterval() == 0) {
            replay = new Replay(60 / GleapConfig.getInstance().getInterval(), 1000 * GleapConfig.getInstance().getInterval());
        }else {
            replay = new Replay(12, 5);
        }

    }

    // Synchronized: network requests are recorded from OkHttp threads.
    public static synchronized GleapBug getInstance() {
        if (instance == null) {
            instance = new GleapBug();
        }
        return instance;
    }

    // Tests only.
    static synchronized void resetForTesting() {
        instance = new GleapBug();
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setPhoneMeta(PhoneMeta phoneMeta) {
        this.phoneMeta = phoneMeta;
    }

    public @Nullable
    PhoneMeta getPhoneMeta() {
        return phoneMeta;
    }

    public void setScreenshot(Bitmap screenshot) {
        this.screenshot = screenshot;
    }

    public Bitmap getScreenshot() {
        return screenshot;
    }

    public JSONArray getLogs() {
        return LogReader.getInstance().getLogs();
    }

    public JSONObject getCustomData() {
        synchronized (customDataLock) {
            return copyJsonObject(customData);
        }
    }

    public JSONObject getTicketAttributes() {
        synchronized (ticketAttributesLock) {
            return copyJsonObject(ticketAttributes);
        }
    }

    private static JSONObject copyJsonObject(JSONObject source) {
        if (source == null) {
            return new JSONObject();
        }
        try {
            return (JSONObject) GleapNetworkLogSanitizer.deepCopy(source);
        } catch (Exception ignore) {
            // Fall back to a shallow copy if deep copy fails on an unexpected value.
            JSONObject shallow = new JSONObject();
            for (Iterator<String> keys = source.keys(); keys.hasNext(); ) {
                String key = keys.next();
                try {
                    shallow.put(key, source.opt(key));
                } catch (JSONException ignored) {
                    // Skip uncopyable key.
                }
            }
            return shallow;
        }
    }

    /**
     * Merges the keys of {@code customData} into the custom data (attachCustomData), like the
     * iOS and JS SDKs: existing keys are overwritten, the others stay. The app's object is
     * copied, so changing it later does not change the custom data.
     */
    public void attachCustomData(JSONObject customData) throws Exception {
        if (customData == null) {
            return;
        }
        JSONObject copy = (JSONObject) GleapNetworkLogSanitizer.deepCopy(customData);
        synchronized (customDataLock) {
            for (Iterator<String> keys = copy.keys(); keys.hasNext(); ) {
                String key = keys.next();
                this.customData.put(key, copy.get(key));
            }
        }
    }

    public void setTicketAttribute(String key, Object value) throws JSONException {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.put(key, value);
        }
    }

    public void setTicketAttribute(String key, int value) throws JSONException {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.put(key, value);
        }
    }

    public void setTicketAttribute(String key, double value) throws JSONException {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.put(key, value);
        }
    }

    public void setTicketAttribute(String key, long value) throws JSONException {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.put(key, value);
        }
    }

    public void setTicketAttribute(String key, boolean value) throws JSONException {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.put(key, value);
        }
    }

    public void unsetTicketAttribute(String key) {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes.remove(key);
        }
    }

    public void clearTicketAttributes() {
        synchronized (ticketAttributesLock) {
            this.ticketAttributes = new JSONObject();
        }
    }

    public void setCustomData(String key, String value) {
        if (key != null && value != null) {
            synchronized (customDataLock) {
                try {
                    this.customData.put(key, value);
                } catch (Exception e) {
                    // Ignore invalid JSON key/value.
                }
            }
        }
    }

    public void removeCustomData(String key) {
        if (key != null) {
            synchronized (customDataLock) {
                try {
                    this.customData.remove(key);
                } catch (Exception ex) {
                    // Ignore removal error.
                }
            }
        }
    }

    public void clearCustomData() {
        synchronized (customDataLock) {
            this.customData = new JSONObject();
        }
    }

    public APPLICATIONTYPE getApplicationType() {
        return applicationType;
    }

    public void setApplicationType(APPLICATIONTYPE applicationType) {
        this.applicationType = applicationType;
    }

    public Replay getReplay() {
        return replay;
    }

    public void setReplay(Replay replay) {
        this.replay = replay;
    }

    public void addRequest(Networklog networklog) {
        try {
            networkBuffer.addNetworkLog(networklog);
        }catch (Exception ex) {}
    }


    /**
     * The network logs to send: the SDK's own entries and the attached ones, oldest first, with the
     * blacklist and the props to ignore applied. Reading does not clear them, so a later ticket
     * still gets them.
     */
    public JSONArray getNetworklogs() {
        try {
            List<JSONObject> entries = new ArrayList<>();
            for (Networklog networklog : networkBuffer.getNetworklogs()) {
                entries.add(networklog.toRawJSON());
            }
            JSONArray attached = networkBuffer.getAttachedNetworkLogs();
            for (int i = 0; i < attached.length(); i++) {
                Object entry = attached.opt(i);
                if (entry instanceof JSONObject) {
                    entries.add((JSONObject) entry);
                }
            }
            sortByDate(entries);

            JSONArray merged = new JSONArray();
            for (JSONObject entry : entries) {
                merged.put(entry);
            }
            return GleapNetworkLogSanitizer.fromConfig().sanitize(merged);
        } catch (Throwable err) {
            return new JSONArray();
        }
    }

    // Stable sort by the ISO date; entries without a readable date keep their place at the end.
    static void sortByDate(List<JSONObject> entries) {
        final Map<JSONObject, Long> times = new IdentityHashMap<>();
        for (JSONObject entry : entries) {
            long time = Long.MAX_VALUE;
            Object date = entry.opt("date");
            if (date instanceof String) {
                try {
                    time = DateUtil.stringToDate((String) date).getTime();
                } catch (Exception ignore) {
                }
            }
            times.put(entry, time);
        }
        Collections.sort(entries, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                long timeA = times.get(a);
                long timeB = times.get(b);
                return timeA < timeB ? -1 : (timeA == timeB ? 0 : 1);
            }
        });
    }

    public void setData(JSONObject data) {
        this.data = data;
    }

    public JSONObject mergeJSONObjects(JSONObject json1, JSONObject json2) throws JSONException {
        JSONObject merged = new JSONObject();

        if (json1 != null) {
            Iterator<String> keys = json1.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                merged.put(key, json1.get(key));
            }
        }

        if (json2 != null) {
            Iterator<String> keys = json2.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                merged.put(key, json2.get(key));
            }
        }

        return merged;
    }

    public JSONObject getData() {
        JSONObject attributesSnapshot = getTicketAttributes();
        try {
            return this.mergeJSONObjects(this.data, attributesSnapshot);
        } catch (Exception exp) {
            // Fall back to base form data if merge fails unexpectedly.
            return this.data;
        }
    }

    public void logEvent(String name, JSONObject data) {
        JSONObject event = new JSONObject();
        try {
            event.put("name", name);
            event.put("data", data);
            event.put("date", dateToString(new Date()));
            addToCustomEventLog(event);
            GleapEventService.getInstance().addEvent(event);
        } catch (Exception ex) {
        }
    }

    public void logEvent(String name) {
        JSONObject event = new JSONObject();
        try {
            event.put("name", name);
            event.put("date", dateToString(new Date()));
            addToCustomEventLog(event);
            GleapEventService.getInstance().addEvent(event);
        } catch (Exception ex) {
        }
    }

    private void addToCustomEventLog(JSONObject event) {
        synchronized (customEventLog) {
            if (customEventLog.length() >= MAX_CUSTOM_EVENTS) {
                customEventLog.remove(0);
            }
            customEventLog.put(event);
        }
    }

    /**
     * @return a copy of the event log, oldest first (events are logged from any thread)
     */
    public JSONArray getCustomEventLog() {
        synchronized (customEventLog) {
            JSONArray copy = new JSONArray();
            for (int i = 0; i < customEventLog.length(); i++) {
                copy.put(customEventLog.opt(i));
            }
            return copy;
        }
    }

    public String getSpamToken() {
        return spamToken;
    }

    public void setSpamToken(String spamToken) {
        this.spamToken = spamToken;
    }

    public String getOutboundId() {
        return outboundId;
    }

    public void setOutboundId(String outboundId) {
        this.outboundId = outboundId;
    }

    public NetworkBuffer getNetworkBuffer() {
        return networkBuffer;
    }

    public String[] getTags() {
        return tags;
    }

    public void setTags(String[] tags) {
        this.tags = tags;
    }
}
