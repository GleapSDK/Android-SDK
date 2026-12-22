package io.gleap;

import static io.gleap.ActivityUtil.getCurrentActivity;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.PowerManager;
import android.os.Process;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import gleap.io.gleap.BuildConfig;

/**
 * Collected environment and device telemetry gathered from the phone (zero extra permissions).
 */
class PhoneMeta {
    private static final double BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0;
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final Context context;
    private static volatile double startTime;
    private static volatile String deviceModel;
    private static volatile String deviceName;
    private static volatile String lastScreenName;
    private static volatile String bundleID;
    private static volatile String systemName;
    private static volatile String systemVersion;
    private static volatile String buildVersionNumber;
    private static volatile String releaseVersionNumber;
    private static final String sdkVersion = BuildConfig.VERSION_NAME;
    private static volatile String[] envDataPropsToIgnore = new String[0];
    private static volatile boolean envDataDisabled = false;

    public PhoneMeta(@NonNull Context context) {
        startTime = new Date().getTime();
        this.context = context;
        getPhoneMeta();
    }

    static void setEnvDataPropsToIgnore(String[] propsToIgnore) {
        envDataPropsToIgnore = propsToIgnore != null ? propsToIgnore.clone() : new String[0];
    }

    static void setEnvDataDisabled(boolean disabled) {
        envDataDisabled = disabled;
    }

    static boolean isEnvDataDisabled() {
        return envDataDisabled;
    }

    /**
     * Gets the meta information for the phone, without the env data props to ignore.
     *
     * @return the meta information gathered from the phone
     * @throws JSONException cannot create JSON Object
     */
    public JSONObject getJSONObj() throws JSONException {
        // Disabled env data is never gathered, rather than gathered and dropped.
        if (envDataDisabled) {
            return new JSONObject();
        }

        return removeIgnoredProps(collectJSONObj());
    }

    static JSONObject removeIgnoredProps(JSONObject envData) {
        for (String prop : envDataPropsToIgnore) {
            envData.remove(prop);
        }
        return envData;
    }

    private JSONObject collectJSONObj() throws JSONException {
        // The app's screen, not the widget on top of it: while the widget is open the screen it
        // was opened from stays the last one.
        Activity current = getCurrentActivity();
        if (current != null && !ActivityUtil.isGleapActivity(current)) {
            lastScreenName = current.getClass().getSimpleName();
        }

        JSONObject obj = new JSONObject();
        putStaticDeviceFields(obj);
        putBatteryAndPowerFields(obj);
        putMemoryFields(obj);
        putCpuFields(obj);
        putNetworkFields(obj);
        putDisplayAndContextFields(obj);
        obj.put("totalDiskSpace", getTotalInternalMemorySize());
        obj.put("totalFreeDiskSpace", getFreeStorage());
        obj.put("buildMode", isDebuggableApp() ? "DEBUG" : "RELEASE");
        obj.put("sdkType", resolveSdkType());
        return obj;
    }

    private void putStaticDeviceFields(JSONObject obj) throws JSONException {
        obj.put("sessionDuration", calculateDuration());
        obj.put("releaseVersionNumber", releaseVersionNumber);
        obj.put("deviceModel", deviceModel);
        obj.put("deviceName", deviceName);
        obj.put("deviceIdentifier", deviceModel);
        obj.put("manufacturer", Build.MANUFACTURER);
        obj.put("bundleID", bundleID);
        obj.put("systemName", systemName);
        obj.put("systemVersion", systemVersion);
        obj.put("apiLevel", Build.VERSION.SDK_INT);
        obj.put("buildVersionNumber", buildVersionNumber);
        obj.put("lastScreenName", lastScreenName);
        obj.put("preferredUserLocale", getLocale());
        obj.put("sdkVersion", sdkVersion);
    }

    private void putBatteryAndPowerFields(JSONObject obj) throws JSONException {
        PowerManager powerManager = null;
        try {
            powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        } catch (Exception ignore) {
            // System service may be unavailable in restricted contexts.
        }
        obj.put("batterySaveMode", powerManager != null && powerManager.isPowerSaveMode());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            try {
                obj.put("thermalStatus", thermalStatusName(powerManager.getCurrentThermalStatus()));
            } catch (Exception ignore) {
                // Ignore OEM thermal service failures.
            }
        }

        Intent batteryStatus = readBatteryIntent();
        obj.put("batteryLevel", extractBatteryLevel(batteryStatus));
        obj.put("phoneChargingStatus", extractBatteryState(batteryStatus));
    }

    private void putMemoryFields(JSONObject obj) throws JSONException {
        Runtime runtime = Runtime.getRuntime();
        long usedBytes = Math.max(0L, runtime.totalMemory() - runtime.freeMemory());
        obj.put("appRAMUsage", (double) (usedBytes / BYTES_PER_MB));
        obj.put("maxHeapMB", runtime.maxMemory() / BYTES_PER_MB);
        obj.put("nativeHeapMB", Debug.getNativeHeapAllocatedSize() / BYTES_PER_MB);

        ActivityManager.MemoryInfo memInfo = readMemoryInfo();
        if (memInfo != null) {
            obj.put("totalRAM", (double) (memInfo.totalMem / BYTES_PER_MB));
            obj.put("availableRAM", memInfo.availMem / BYTES_PER_MB);
            obj.put("lowMemory", memInfo.lowMemory);
        } else {
            obj.put("totalRAM", 0d);
        }
    }

    private void putCpuFields(JSONObject obj) throws JSONException {
        obj.put("cpuCores", Runtime.getRuntime().availableProcessors());
        obj.put("appCpuTimeMs", Process.getElapsedCpuTime());
        String abi = primaryCpuAbi();
        if (abi != null && !abi.isEmpty()) {
            obj.put("cpuAbi", abi);
        }
    }

    private void putNetworkFields(JSONObject obj) throws JSONException {
        String status = "";
        Boolean metered = null;
        Boolean validated = null;

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_NETWORK_STATE)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                ConnectivityManager cm =
                        (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    status = readNetworkStatus(cm);
                    metered = cm.isActiveNetworkMetered();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        @SuppressLint("MissingPermission") Network active = cm.getActiveNetwork();
                        @SuppressLint("MissingPermission") NetworkCapabilities caps =
                                active != null ? cm.getNetworkCapabilities(active) : null;
                        validated = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                    }
                }
            } catch (SecurityException ignore) {
                // Host app may strip ACCESS_NETWORK_STATE or deny it on some OEM builds.
            } catch (Exception ignore) {
                // ConnectivityManager can throw RuntimeException on rare OEM IPC failures.
            }
        }

        obj.put("networkStatus", status);
        if (metered != null) {
            obj.put("networkMetered", metered);
        }
        if (validated != null) {
            obj.put("networkValidated", validated);
        }
    }

    private void putDisplayAndContextFields(JSONObject obj) throws JSONException {
        try {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            obj.put("screenWidth", dm.widthPixels);
            obj.put("screenHeight", dm.heightPixels);
            obj.put("devicePixelRatio", getDensityName(dm.density));
        } catch (Exception ignore) {
            // Resources may be unavailable in non-UI contexts.
        }
        obj.put("timezone", TimeZone.getDefault().getID());
        obj.put("orientation", getOrientation());
    }

    private static String resolveSdkType() {
        APPLICATIONTYPE type = GleapBug.getInstance().getApplicationType();
        if (type == APPLICATIONTYPE.FLUTTER) {
            return "Flutter/Android";
        }
        if (type == APPLICATIONTYPE.REACTNATIVE) {
            return "ReactNative/Android";
        }
        if (type == APPLICATIONTYPE.CORDOVA) {
            return "Cordova/Android";
        }
        if (type == APPLICATIONTYPE.CAPACITOR) {
            return "Capacitor/Android";
        }
        return "Android";
    }

    @SuppressWarnings("deprecation")
    private void getPhoneMeta() {
        PackageManager packageManager = context.getPackageManager();
        if (packageManager != null) {
            try {
                PackageInfo packageInfo = packageManager.getPackageInfo(context.getPackageName(), 0);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    buildVersionNumber = Long.toString(packageInfo.getLongVersionCode());
                } else {
                    buildVersionNumber = Integer.toString(packageInfo.versionCode);
                }
                releaseVersionNumber = packageInfo.versionName;
                bundleID = packageInfo.packageName;
            } catch (PackageManager.NameNotFoundException e) {
                bundleID = context.getPackageName();
            }
        }

        deviceModel = Build.MODEL;
        deviceName = Build.DEVICE;
        systemName = "Android";
        systemVersion = Build.VERSION.RELEASE;
    }

    public static String calculateDuration() {
        return Double.toString(calculateDurationInDouble());
    }

    public static double calculateDurationInDouble() {
        double started = startTime;
        if (started <= 0) {
            return 0.0;
        }
        double timeDif = (new Date().getTime() - started) / 1000.0;
        return timeDif < 0 ? 0.0 : timeDif;
    }

    private boolean isDebuggableApp() {
        try {
            return (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private String readNetworkStatus(ConnectivityManager cm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return "OFFLINE";
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return networkTypeFromCapabilities(caps);
        }
        NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
        return activeNetwork != null ? networkTypeFromLegacyType(activeNetwork.getType()) : "OFFLINE";
    }

    // Before Android 6; the names match networkTypeFromCapabilities.
    @SuppressWarnings("deprecation")
    static String networkTypeFromLegacyType(int type) {
        switch (type) {
            case ConnectivityManager.TYPE_VPN:
                return "VPN";
            case ConnectivityManager.TYPE_WIFI:
                return "WIFI";
            case ConnectivityManager.TYPE_MOBILE:
                return "CELLULAR";
            case ConnectivityManager.TYPE_ETHERNET:
                return "ETHERNET";
            default:
                return "OTHER";
        }
    }

    private static String networkTypeFromCapabilities(NetworkCapabilities caps) {
        if (caps == null) {
            return "OFFLINE";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return "VPN";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return "WIFI";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return "CELLULAR";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                return "ETHERNET";
            }
        }
        return "OTHER";
    }

    private Intent readBatteryIntent() {
        try {
            IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            return context.registerReceiver(null, ifilter);
        } catch (Exception ignore) {
            return null;
        }
    }

    static float computeBatteryLevel(int level, int scale) {
        if (level < 0 || scale <= 0) {
            return -1f;
        }
        return (level * 100f) / (float) scale;
    }

    private static float extractBatteryLevel(Intent batteryStatus) {
        if (batteryStatus == null) {
            return -1f;
        }
        int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        return computeBatteryLevel(level, scale);
    }

    static String formatBatteryState(int status, int chargePlug) {
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
            if (chargePlug == BatteryManager.BATTERY_PLUGGED_USB) {
                return "Charging (USB)";
            }
            if (chargePlug == BatteryManager.BATTERY_PLUGGED_AC) {
                return "Charging (AC)";
            }
            if (chargePlug == BatteryManager.BATTERY_PLUGGED_WIRELESS) {
                return "Charging (Wireless)";
            }
            return "Charging";
        }
        if (status == BatteryManager.BATTERY_STATUS_FULL) {
            return "Full";
        }
        return "Unplugged";
    }

    private static String extractBatteryState(Intent batteryStatus) {
        if (batteryStatus == null) {
            return "Unknown";
        }
        int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int chargePlug = batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        return formatBatteryState(status, chargePlug);
    }

    static String thermalStatusName(int status) {
        switch (status) {
            case PowerManager.THERMAL_STATUS_NONE:
                return "NONE";
            case PowerManager.THERMAL_STATUS_LIGHT:
                return "LIGHT";
            case PowerManager.THERMAL_STATUS_MODERATE:
                return "MODERATE";
            case PowerManager.THERMAL_STATUS_SEVERE:
                return "SEVERE";
            case PowerManager.THERMAL_STATUS_CRITICAL:
                return "CRITICAL";
            case PowerManager.THERMAL_STATUS_EMERGENCY:
                return "EMERGENCY";
            case PowerManager.THERMAL_STATUS_SHUTDOWN:
                return "SHUTDOWN";
            default:
                return "UNKNOWN";
        }
    }

    private ActivityManager.MemoryInfo readMemoryInfo() {
        try {
            ActivityManager actManager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (actManager == null) {
                return null;
            }
            ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
            actManager.getMemoryInfo(memInfo);
            return memInfo;
        } catch (Exception ignore) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static String primaryCpuAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis != null && abis.length > 0) {
            return abis[0];
        }
        return Build.CPU_ABI;
    }

    private String getOrientation() {
        try {
            Configuration config = context.getResources().getConfiguration();
            if (config != null) {
                if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    return "landscape";
                }
                if (config.orientation == Configuration.ORIENTATION_PORTRAIT) {
                    return "portrait";
                }
            }
        } catch (Exception ignore) {
            // Fall back to unknown if configuration cannot be read.
        }
        return "unknown";
    }

    // Telemetry only (reports free disk space, does not allocate files).
    @SuppressLint("UsableSpace")
    public double getFreeStorage() {
        try {
            File filesDir = context.getFilesDir();
            if (filesDir == null) {
                return 0.0;
            }
            return filesDir.getUsableSpace() / BYTES_PER_GB;
        } catch (Exception ignore) {
            return 0.0;
        }
    }

    public double getTotalInternalMemorySize() {
        try {
            File filesDir = context.getFilesDir();
            if (filesDir == null) {
                return 0.0;
            }
            return filesDir.getTotalSpace() / BYTES_PER_GB;
        } catch (Exception ignore) {
            return 0.0;
        }
    }

    public String getLocale() {
        return Locale.getDefault().getLanguage();
    }

    public void setLastScreen(String lastScreenName) {
        PhoneMeta.lastScreenName = lastScreenName;
    }

    private static String getDensityName(float density) {
        if (density >= 4.0) {
            return "xxxhdpi";
        }
        if (density >= 3.0) {
            return "xxhdpi";
        }
        if (density >= 2.0) {
            return "xhdpi";
        }
        if (density >= 1.5) {
            return "hdpi";
        }
        if (density >= 1.0) {
            return "mdpi";
        }
        return "ldpi";
    }
}
