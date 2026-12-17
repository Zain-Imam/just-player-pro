package com.brouken.player.network;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.util.List;

public final class NetworkProvider extends ContentProvider {
    public static boolean isRemote(Uri uri) {
        return uri != null && "content".equals(uri.getScheme())
                && (com.brouken.player.BuildConfig.APPLICATION_ID + ".network").equals(uri.getAuthority());
    }

    public static Uri addressOf(Context context, Uri uri) {
        if (!isRemote(uri)) return uri;
        List<String> path = uri.getPathSegments();
        if (path.size() < 2) return null;
        try {
            Server server = Server.load(context, path.get(0));
            return server.child(path.subList(1, path.size()));
        } catch (Exception unavailable) {
            return null;
        }
    }

    @Override public boolean onCreate() { return true; }

    static Uri file(Context context, Server server, List<String> path, RemoteFiles.Entry entry) {
        Uri.Builder uri = new Uri.Builder().scheme("content")
                .authority(context.getPackageName() + ".network").appendPath(server.id);
        for (String part : path) uri.appendPath(part);
        return uri.appendPath(entry.name).appendQueryParameter("size", Long.toString(entry.size)).build();
    }

    static long size(Uri uri) {
        try { return Long.parseLong(uri.getQueryParameter("size")); }
        catch (NumberFormatException ignored) { return -1; }
    }

    @Override public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        String ext = name == null ? "" : name.substring(name.lastIndexOf('.') + 1);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase(java.util.Locale.ROOT));
        return mime == null ? "application/octet-stream" : mime;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : columns) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(uri.getLastPathSegment());
            else if (OpenableColumns.SIZE.equals(column) && size(uri) >= 0) row.add(size(uri));
            else row.add(null);
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
