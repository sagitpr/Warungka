package com.warungka.app;

import android.app.Application;

import com.warungka.app.data.sync.OfflineSyncDispatcher;
import com.warungka.app.utils.AppLogger;
import com.warungka.app.utils.NotificationHelper;

/**
 * Application entry point initializing notification channels, safe crash logging,
 * and offline sync checks.
 */
public class WarungKaApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        installCrashLogger();
        new com.warungka.app.utils.SessionManager(this);
        NotificationHelper.createChannels(this);
        OfflineSyncDispatcher.flushAsync(this);
    }

    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            AppLogger.e("CrashGuard", "Uncaught exception on thread " + thread.getName(), throwable);
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }
}
