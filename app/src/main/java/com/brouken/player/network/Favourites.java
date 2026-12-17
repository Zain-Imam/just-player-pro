package com.brouken.player.network;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class Favourites {
    private static final String KEY = "items";

    final String serverId;
    final List<String> path;
    final RemoteFiles.Entry entry;
    final Dlna.Server dlnaServer;
    final Dlna.Item dlnaItem;

    Favourites(String serverId, List<String> path, RemoteFiles.Entry entry) {
        this(serverId, path, entry, null, null);
    }

    Favourites(Dlna.Server server, Dlna.Item item) {
        this(server.control.toString(), java.util.Collections.emptyList(),
                new RemoteFiles.Entry(item.name, item.folder, -1), server, item);
    }

    private Favourites(String serverId, List<String> path, RemoteFiles.Entry entry,
                       Dlna.Server dlnaServer, Dlna.Item dlnaItem) {
        this.serverId = serverId;
        this.path = new ArrayList<>(path);
        this.entry = entry;
        this.dlnaServer = dlnaServer;
        this.dlnaItem = dlnaItem;
    }

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("network-favourites", Context.MODE_PRIVATE);
    }

    private boolean matches(Favourites item) {
        if (dlnaItem != null || item.dlnaItem != null) {
            return dlnaItem != null && item.dlnaItem != null && serverId.equals(item.serverId)
                    && dlnaItem.id.equals(item.dlnaItem.id);
        }
        return serverId.equals(item.serverId) && path.equals(item.path)
                && entry.name.equals(item.entry.name) && entry.directory == item.entry.directory;
    }

    static List<Favourites> load(Context context) {
        List<Favourites> items = new ArrayList<>();
        try {
            return read(new JSONArray(store(context).getString(KEY, "[]")));
        } catch (JSONException ignored) {
        }
        return items;
    }

    static List<Favourites> read(JSONArray array) throws JSONException {
        List<Favourites> items = new ArrayList<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            JSONObject row = array.getJSONObject(i);
            JSONObject dlna = row.optJSONObject("dlna");
            if (dlna != null) {
                boolean folder = row.getBoolean("folder");
                okhttp3.HttpUrl control = dlnaUrl(dlna, "control");
                String service = dlna.getString("service");
                if (!service.matches("urn:schemas-upnp-org:service:ContentDirectory:[0-9]+")) {
                    throw new JSONException("Invalid DLNA service");
                }
                items.add(new Favourites(new Dlna.Server(dlna.getString("serverName"), control, service),
                        new Dlna.Item(dlna.getString("itemId"), row.getString("name"), folder,
                                folder ? null : dlnaUrl(dlna, "stream"))));
                continue;
            }
            JSONArray segments = row.getJSONArray("path");
            List<String> path = new ArrayList<>();
            for (int j = 0; j < segments.length(); j++) path.add(segments.getString(j));
            items.add(new Favourites(row.getString("server"), path, new RemoteFiles.Entry(
                    row.getString("name"), row.getBoolean("folder"), -1)));
        }
        return items;
    }

    private static okhttp3.HttpUrl dlnaUrl(JSONObject item, String key) throws JSONException {
        okhttp3.HttpUrl url = okhttp3.HttpUrl.parse(item.getString(key));
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()) {
            throw new JSONException("Invalid DLNA URL");
        }
        return url;
    }

    boolean contains(Context context) {
        for (Favourites item : load(context)) {
            if (matches(item)) return true;
        }
        return false;
    }

    void set(Context context, boolean keep) {
        synchronized (Favourites.class) {
            List<Favourites> items = load(context);
            items.removeIf(this::matches);
            if (keep) items.add(this);
            save(context, items);
        }
    }

    static synchronized void removeServer(Context context, String serverId) {
        List<Favourites> items = load(context);
        if (items.removeIf(item -> item.serverId.equals(serverId))) save(context, items);
    }

    private static void save(Context context, List<Favourites> items) {
        try {
            store(context).edit().putString(KEY, write(items).toString()).apply();
        } catch (JSONException invalid) {
        }
    }

    static JSONArray write(List<Favourites> items) throws JSONException {
        JSONArray array = new JSONArray();
        for (Favourites item : items) {
            JSONObject row = new JSONObject().put("server", item.serverId)
                    .put("path", new JSONArray(item.path)).put("name", item.entry.name)
                    .put("folder", item.entry.directory);
            if (item.dlnaItem != null) {
                row.put("dlna", new JSONObject().put("control", item.serverId)
                        .put("serverName", item.dlnaServer.name).put("service", item.dlnaServer.service)
                        .put("itemId", item.dlnaItem.id)
                        .put("stream", item.dlnaItem.stream == null ? null : item.dlnaItem.stream.toString()));
            }
            array.put(row);
        }
        return array;
    }
}
