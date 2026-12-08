package com.brouken.player;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

// Sample main-thread stalls in debuggable builds.
final class StallWatch {

    private static final long STUCK_MS = 800;

    private StallWatch() {
    }

    static void start(final Context context) {
        if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            return;
        }
        final Handler main = new Handler(Looper.getMainLooper());
        final Thread mainThread = Looper.getMainLooper().getThread();
        final long[] answered = {SystemClock.uptimeMillis()};
        final Thread watcher = new Thread(() -> {
            long reportedFor = -1;
            while (true) {
                main.post(() -> answered[0] = SystemClock.uptimeMillis());
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    return;
                }
                final long stuck = SystemClock.uptimeMillis() - answered[0];
                if (stuck < STUCK_MS) {
                    reportedFor = -1;
                    continue;
                }
                if (reportedFor >= 0 && stuck - reportedFor < 500) {
                    continue;
                }
                reportedFor = stuck;
                final StringBuilder where = new StringBuilder();
                final StackTraceElement[] stack = mainThread.getStackTrace();
                for (int i = 0; i < stack.length && i < 14; i++) {
                    where.append("\n    at ").append(stack[i]);
                }
                Log.w(Utils.TAG, "STALL main thread stuck " + stuck + "ms" + where);
            }
        }, "jpp-stall-watch");
        watcher.setDaemon(true);
        watcher.start();
    }
}
