package com.brouken.player;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.io.File;

final class Clipboard {

    private Clipboard() {
    }

    @Nullable
    static String textFor(final Context context, @Nullable final Uri uri) {
        if (uri == null) {
            return null;
        }
        final String scheme = uri.getScheme();

        if (History.isNetworkUri(uri)) {
            return uri.toString();
        }

        if ("file".equals(scheme)) {
            final String path = uri.getPath();
            return path != null ? path : uri.toString();
        }

        final String resolved = pathOf(context, uri);
        return resolved != null ? resolved : uri.toString();
    }

    // only MediaStore items still expose a path; other providers have none
    @Nullable
    private static String pathOf(final Context context, final Uri uri) {
        if (!"content".equals(uri.getScheme())) {
            return null;
        }
        final String column = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? android.provider.MediaStore.MediaColumns.DATA
                : "_data";
        try (android.database.Cursor cursor = context.getContentResolver()
                .query(uri, new String[]{column}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                final int index = cursor.getColumnIndex(column);
                if (index >= 0) {
                    final String path = cursor.getString(index);
                    if (path != null && !path.isEmpty() && new File(path).exists()) {
                        return path;
                    }
                }
            }
        } catch (Exception unavailable) {
        }
        return null;
    }

    static void copy(final Context context, @Nullable final Uri uri, final CharSequence label) {
        copy(context, uri, label, false);
    }

    static boolean isProtectedLink(final Uri uri) {
        if (!uri.isHierarchical()) return false;
        if (uri.getUserInfo() != null) return true;
        for (final String name : uri.getQueryParameterNames()) {
            if (isCredentialParameter(name)) return true;
        }
        final String fragment = uri.getFragment();
        if (fragment != null) {
            for (final String pair : fragment.split("&")) {
                final int separator = pair.indexOf('=');
                if (separator > 0 && isCredentialParameter(pair.substring(0, separator))) return true;
            }
        }
        return false;
    }

    private static boolean isCredentialParameter(final String name) {
        final String key = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return key.contains("token") || key.contains("signature") || key.contains("credential")
                || key.contains("password") || key.contains("apikey") || key.equals("sig")
                || key.equals("auth") || key.equals("authorization") || key.equals("key")
                || key.equals("policy") || key.equals("pwd");
    }

    // Android 13+ confirms copies itself; a sensitive link stays out of its preview
    static void copy(final Context context, @Nullable final Uri uri, final CharSequence label,
                     final boolean sensitive) {
        copyText(context, textFor(context, uri), label, sensitive);
    }

    static void copyText(final Context context, @Nullable final String text,
                         final CharSequence label, final boolean sensitive) {
        if (text == null) {
            Toast.makeText(context, R.string.copy_nothing, Toast.LENGTH_SHORT).show();
            return;
        }
        final ClipboardManager manager =
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) {
            Toast.makeText(context, R.string.copy_nothing, Toast.LENGTH_SHORT).show();
            return;
        }
        final ClipData clip = ClipData.newPlainText(label, text);
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            final android.os.PersistableBundle extras = new android.os.PersistableBundle();
            extras.putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
        manager.setPrimaryClip(clip);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || (sensitive && Utils.isTvBox(context))) {
            Toast.makeText(context, R.string.copy_done, Toast.LENGTH_SHORT).show();
        }
    }
}
