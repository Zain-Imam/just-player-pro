package com.brouken.player;

import android.app.Application;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

// background crashes are logged; the main thread keeps the default handler
public final class App extends Application {

    // why the app last ended, from Android 11: a freeze or a native crash leaves its own record
    private void logLastExit() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            return;
        }
        new Thread(() -> {
            try {
                final android.app.ActivityManager manager = getSystemService(android.app.ActivityManager.class);
                for (final android.app.ApplicationExitInfo exit
                        : manager.getHistoricalProcessExitReasons(getPackageName(), 0, 3)) {
                    final int reason = exit.getReason();
                    if (reason == android.app.ApplicationExitInfo.REASON_ANR
                            || reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE
                            || reason == android.app.ApplicationExitInfo.REASON_CRASH) {
                        android.util.Log.w(Utils.TAG, "Earlier exit: " + exit.getDescription()
                                + " (reason " + reason + ", " + new java.util.Date(exit.getTimestamp()) + ")");
                    }
                }
            } catch (Throwable ignored) {
            }
        }, "exit-reasons").start();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        com.brouken.player.mpv.MpvHdrEngine.recoverStartup(this);
        AppLanguage.start(this);
        ImageCache.init(this);
        Showcase.start(this);
        AppTheme.start(this);
        HomeActivity.settleLayout(this);
        logLastExit();
        StallWatch.start(this);

        final Thread.UncaughtExceptionHandler existing =
                Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            if (thread == getMainLooper().getThread() || existing == null) {
                if (existing != null) {
                    existing.uncaughtException(thread, error);
                }
                return;
            }
            Utils.log("Background thread " + thread.getName() + " failed: " + error);
            if (BuildConfig.DEBUG) {
                error.printStackTrace();
            }
        });
    }

    @Override
    public void onConfigurationChanged(@NonNull final Configuration config) {
        super.onConfigurationChanged(config);
        AppLanguage.keep(this);
    }
}
