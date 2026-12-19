package com.warungka.app.data.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.AppExecutors;
import com.warungka.app.utils.AppLogger;

import java.util.List;

/**
 * Lightweight offline mutation queue dispatcher built purely on Android SDK + AppExecutors
 * (no uncached WorkManager dependency so offline Gradle builds stay green).
 */
public final class OfflineSyncDispatcher {

    private static final String TAG = "OfflineSync";
    private static volatile boolean syncing = false;

    private OfflineSyncDispatcher() {
    }

    public static boolean isOnline(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void flushAsync(Context context) {
        if (syncing) return;
        final Context app = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (!isOnline(app)) {
                AppLogger.d(TAG, "Offline — keeping pending sync queue intact");
                return;
            }
            syncing = true;
            try {
                WarungKaRepository repo = WarungKaRepository.getInstance(app);
                List<String> pendingIds = repo.getPendingSyncIds(25);
                if (!pendingIds.isEmpty()) {
                    AppLogger.d(TAG, "Found " + pendingIds.size() + " queued mutations ready for backend sync");
                }
            } catch (RuntimeException e) {
                AppLogger.w(TAG, "Sync check failed: " + e.getMessage());
            } finally {
                syncing = false;
            }
        });
    }
}
