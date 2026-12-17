package com.brouken.player.network;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONObject;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

final class Server {
    private static final String ORDER = "_order";
    final String id, address, user, password, fingerprint;
    final Uri root;
    final String name;

    Server(String id, String address, String user, String password, String fingerprint) {
        this(id, address, user, password, fingerprint, "");
    }

    Server(String id, String address, String user, String password, String fingerprint, String name) {
        this.id = id;
        this.name = name.trim();
        this.address = address.endsWith("/") ? address : address + "/";
        this.root = Uri.parse(this.address);
        this.user = user;
        this.password = password;
        this.fingerprint = fingerprint;
    }

    String label() {
        return name.isEmpty() ? address : name;
    }

    private static synchronized SecretKey key() throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        String alias = "network-servers";
        if (keys.containsAlias(alias)) return (SecretKey) keys.getKey(alias, null);
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private static android.content.SharedPreferences store(Context context) {
        return context.getSharedPreferences("network-servers", Context.MODE_PRIVATE);
    }

    void save(Context context) throws Exception {
        final String encrypted = encrypted();
        synchronized (Server.class) {
            final List<String> order = ids(context);
            if (!order.contains(id)) order.add(id);
            store(context).edit().putString(id, encrypted)
                    .putString(ORDER, android.text.TextUtils.join(",", order)).apply();
        }
    }

    JSONObject data() throws Exception {
        return new JSONObject().put("address", address).put("user", user)
                .put("password", password).put("fingerprint", fingerprint).put("name", name);
    }

    String encrypted() throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] data = cipher.doFinal(data().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)
                + "." + Base64.encodeToString(data, Base64.NO_WRAP);
    }

    static Server load(Context context, String id) throws Exception {
        String[] fields = store(context).getString(id, "").split("\\.");
        if (fields.length != 2) throw new java.io.IOException("Unknown server");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(fields[0], 0)));
        JSONObject json = new JSONObject(new String(cipher.doFinal(Base64.decode(fields[1], 0)),
                java.nio.charset.StandardCharsets.UTF_8));
        return fromData(id, json);
    }

    static Server fromData(String id, JSONObject data) throws Exception {
        return new Server(id, data.getString("address"), data.getString("user"),
                data.getString("password"), data.getString("fingerprint"), data.optString("name"));
    }

    static boolean sameAddress(Server one, Server two) {
        return one.address.equals(two.address) && one.user.equals(two.user);
    }

    static boolean valid(Server server) {
        String scheme = server.root.getScheme();
        return scheme != null && java.util.Arrays.asList("http", "https", "smb", "sftp", "ftp").contains(scheme)
                && server.root.getHost() != null && server.root.getUserInfo() == null
                && server.root.getFragment() == null && server.root.getQuery() == null
                && (!"sftp".equals(scheme) || server.fingerprint.matches("SHA256:[A-Za-z0-9+/]{43}"));
    }

    static synchronized void restore(Context context, List<Server> servers, List<String> order) throws Exception {
        android.content.SharedPreferences.Editor editor = store(context).edit();
        for (Server server : servers) editor.putString(server.id, server.encrypted());
        if (!editor.putString(ORDER, android.text.TextUtils.join(",", order)).commit()) {
            throw new java.io.IOException("Could not restore network servers");
        }
    }

    static List<String> ids(Context context) {
        android.content.SharedPreferences preferences = store(context);
        List<String> remaining = new ArrayList<>(preferences.getAll().keySet());
        remaining.remove(ORDER);
        List<String> ordered = new ArrayList<>();
        for (String id : preferences.getString(ORDER, "").split(",")) {
            if (remaining.remove(id)) ordered.add(id);
        }
        java.util.Collections.sort(remaining);
        ordered.addAll(remaining);
        return ordered;
    }

    static synchronized void move(Context context, String id, int position) {
        List<String> ids = ids(context);
        if (!ids.remove(id)) return;
        ids.add(Math.max(0, Math.min(position, ids.size())), id);
        store(context).edit().putString(ORDER, android.text.TextUtils.join(",", ids)).apply();
    }

    void remove(Context context) {
        synchronized (Server.class) {
            List<String> remaining = ids(context);
            remaining.remove(id);
            store(context).edit().remove(id)
                    .putString(ORDER, android.text.TextUtils.join(",", remaining)).apply();
        }
    }

    Uri child(List<String> segments) {
        Uri.Builder builder = root.buildUpon();
        for (String segment : segments) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")
                    || segment.contains("/") || segment.contains("\\") || segment.contains("\r")
                    || segment.contains("\n")) throw new IllegalArgumentException("Invalid path");
            builder.appendPath(segment);
        }
        return builder.build();
    }
}
