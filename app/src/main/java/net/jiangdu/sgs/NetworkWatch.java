package net.jiangdu.sgs;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

/**
 * Follows the app's default route without sending probes. All lifecycle calls
 * and notifications run on the main thread. A route is not a game-session ACK.
 */
final class NetworkWatch {
    interface Listener { void changed(boolean online); }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ConnectivityManager manager;
    private Callback registration;
    private Network active;
    private boolean connected = true, announced = true;
    private Runnable pending;

    NetworkWatch(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    boolean online() { return connected; }

    void start() {
        if (registration != null) return;
        try {
            manager = context.getSystemService(ConnectivityManager.class);
            if (manager != null) {
                registration = new Callback();
                manager.registerDefaultNetworkCallback(registration, main);
                // Initial offline devices receive no onLost until a route has
                // existed. Take one snapshot outside of the network callbacks.
                active = manager.getActiveNetwork();
                connected = active != null && usable(manager.getNetworkCapabilities(active));
            } else connected = true;
        } catch (RuntimeException e) {
            // Missing permission, callback quota or a broken system service:
            // let HTTPS decide instead of waiting forever for a notification.
            stop();
            connected = true;
        }
        main.post(this::announce);
    }

    void stop() {
        Callback old = registration;
        registration = null;
        active = null;
        pending = null;
        main.removeCallbacksAndMessages(null);
        if (old != null) {
            try { manager.unregisterNetworkCallback(old); } catch (RuntimeException ignored) {}
        }
        manager = null;
    }

    private static boolean usable(NetworkCapabilities caps) {
        // Some networks allow the game even when Android's validation server
        // cannot be reached. Unknown capabilities also permit a real request.
        return caps == null || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void announce() {
        if (connected == announced) return;
        announced = connected;
        listener.changed(connected);
    }

    private void schedule(boolean next) {
        if (next == connected) {
            if (pending != null) main.removeCallbacks(pending);
            pending = null;
            return;
        }
        // More than one capabilities update during a transition must not
        // keep pushing the delivery deadline back.
        if (pending != null) return;
        pending = () -> {
            pending = null;
            connected = next;
            announce();
        };
        main.postDelayed(pending, next ? 300L : 900L);
    }

    private final class Callback extends ConnectivityManager.NetworkCallback {
        @Override public void onAvailable(Network network) {
            if (registration != this) return;
            active = network;
            // On Android 8+ the capabilities callback follows onAvailable.
            schedule(true);
        }

        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (registration == this && network.equals(active)) schedule(usable(caps));
        }

        @Override public void onLost(Network network) {
            if (registration != this || !network.equals(active)) return;
            active = null;
            schedule(false);
        }
    }
}
