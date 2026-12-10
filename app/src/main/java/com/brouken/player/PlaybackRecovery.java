package com.brouken.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class PlaybackRecovery {
    private static final String ACTIVE = "active";
    private static SharedPreferences state;
    private static String interrupted;
    private static String current;
    private static Object owner;

    private PlaybackRecovery() {}

    private static void load(final Context context) {
        if (state != null) return;
        state = context.getSharedPreferences("playback-recovery", Context.MODE_PRIVATE);
        interrupted = state.getString(ACTIVE, null);
    }

    static boolean wasInterrupted(final Context context, @Nullable final Uri uri) {
        load(context);
        return interrupted != null && uri != null && interrupted.equals(key(uri));
    }

    static void begin(final Context context, final Object activity, final Uri uri) {
        load(context);
        final String next = key(uri);
        owner = activity;
        if (next.equals(current)) return;
        current = next;
        interrupted = null;
        // Persist before playback enters native code, where a fatal signal can kill the process.
        state.edit().putString(ACTIVE, current).commit();
    }

    static void finish(final Object activity) {
        if (owner != activity) return;
        owner = null;
        current = null;
        state.edit().remove(ACTIVE).commit();
    }

    private static String key(final Uri uri) {
        try {
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(uri.toString().getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
