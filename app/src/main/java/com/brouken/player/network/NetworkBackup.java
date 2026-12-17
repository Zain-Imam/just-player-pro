package com.brouken.player.network;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class NetworkBackup {
    private NetworkBackup() {}

    public static JSONObject export(Context context) throws Exception {
        JSONArray profiles = new JSONArray();
        for (String id : Server.ids(context)) {
            profiles.put(Server.load(context, id).data().put("id", id));
        }
        return new JSONObject().put("servers", profiles)
                .put("favourites", Favourites.write(Favourites.load(context)));
    }

    public static void validate(JSONObject data) throws Exception {
        Set<String> ids = new LinkedHashSet<>();
        JSONArray profiles = data.getJSONArray("servers");
        for (int i = 0; i < profiles.length(); i++) {
            JSONObject profile = profiles.getJSONObject(i);
            String id = profile.getString("id");
            if (!UUID.fromString(id).toString().equals(id) || !ids.add(id)
                    || !Server.valid(Server.fromData(id, profile))) {
                throw new IOException("Invalid network profile");
            }
        }
        for (Favourites item : Favourites.read(data.getJSONArray("favourites"))) {
            if (item.dlnaItem != null) continue;
            if (!ids.contains(item.serverId)) throw new IOException("Unknown network profile");
            List<String> path = new ArrayList<>(item.path);
            path.add(item.entry.name);
            for (String part : path) {
                if (part.isEmpty() || part.equals(".") || part.equals("..")
                        || part.indexOf('/') >= 0 || part.indexOf('\\') >= 0
                        || part.indexOf('\r') >= 0 || part.indexOf('\n') >= 0) {
                    throw new IOException("Invalid favourite path");
                }
            }
        }
    }

    public static Map<String, String> restore(Context context, JSONObject data) throws Exception {
        validate(data);
        List<String> localOrder = Server.ids(context);
        Map<String, Server> local = new LinkedHashMap<>();
        for (String id : localOrder) {
            try {
                local.put(id, Server.load(context, id));
            } catch (Exception unavailable) {
                // Leave an unreadable existing profile in place.
            }
        }
        List<Server> imported = new ArrayList<>();
        Map<String, String> ids = new LinkedHashMap<>();
        Set<String> order = new LinkedHashSet<>();
        JSONArray profiles = data.getJSONArray("servers");
        for (int i = 0; i < profiles.length(); i++) {
            JSONObject profile = profiles.getJSONObject(i);
            String originalId = profile.getString("id");
            Server server = Server.fromData(originalId, profile);
            String id = originalId;
            boolean found = false;
            for (Server saved : local.values()) {
                if (Server.sameAddress(saved, server)) {
                    id = saved.id;
                    found = true;
                    break;
                }
            }
            if (!found && localOrder.contains(id)) id = UUID.randomUUID().toString();
            if (!found) {
                Server created = Server.fromData(id, profile);
                imported.add(created);
                local.put(id, created);
            }
            ids.put(originalId, id);
            order.add(id);
        }
        order.addAll(localOrder);
        Server.restore(context, imported, new ArrayList<>(order));
        for (Favourites item : Favourites.read(data.getJSONArray("favourites"))) {
            Favourites restored = item.dlnaItem != null ? item
                    : new Favourites(ids.get(item.serverId), item.path, item.entry);
            if (!restored.contains(context)) restored.set(context, true);
        }
        return ids;
    }
}
