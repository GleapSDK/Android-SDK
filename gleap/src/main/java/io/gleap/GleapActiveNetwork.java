package io.gleap;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

/**
 * What {@code ConnectivityManager#getActiveNetworkInfo} told about the default network, read
 * from the network's capabilities where they give the same answer. Needs ACCESS_NETWORK_STATE.
 */
final class GleapActiveNetwork {
    private GleapActiveNetwork() {}

    /** Whether the default network is connected, as {@code NetworkInfo#isConnected} said. */
    static boolean isConnected(ConnectivityManager cm) {
        // NOT_SUSPENDED exists from Android 9; before it only NetworkInfo knows a suspended network.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Network network = cm.getActiveNetwork();
            if (network == null) {
                // No default network, or it is blocked for this app: NetworkInfo said not connected.
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null) {
                return false;
            }
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
            }
        }
        return legacyIsConnected(cm);
    }

    /** The default network's type name ("WIFI", "MOBILE", ...) as NetworkInfo gave it, or "". */
    static String typeName(ConnectivityManager cm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            String name = typeNameFromCapabilities(cm);
            if (name != null) {
                return name;
            }
        }
        return legacyTypeName(cm);
    }

    // Null where NetworkInfo answered differently or capabilities cannot tell: no or a blocked
    // default network (NetworkInfo still named it), a VPN (NetworkInfo named the network under
    // it), and transports whose type name the network's own service chose ("Ethernet", ...).
    @Nullable
    @RequiresApi(Build.VERSION_CODES.M)
    private static String typeNameFromCapabilities(ConnectivityManager cm) {
        Network network = cm.getActiveNetwork();
        NetworkCapabilities caps = network != null ? cm.getNetworkCapabilities(network) : null;
        if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return null;
        }
        boolean wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        if (wifi == cellular) {
            return null;
        }
        return wifi ? "WIFI" : "MOBILE";
    }

    @SuppressWarnings("deprecation")
    private static boolean legacyIsConnected(ConnectivityManager cm) {
        android.net.NetworkInfo info = cm.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    @SuppressWarnings("deprecation")
    private static String legacyTypeName(ConnectivityManager cm) {
        android.net.NetworkInfo info = cm.getActiveNetworkInfo();
        return info != null ? info.getTypeName() : "";
    }
}
