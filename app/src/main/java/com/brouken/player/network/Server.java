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
        JSONObject json = new JSONObject().put("address", address).put("user", user)
                .put("password", password).put("fingerprint", fingerprint).put("name", name);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] data = cipher.doFinal(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        store(context).edit().putString(id, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)
                + "." + Base64.encodeToString(data, Base64.NO_WRAP)).apply();
    }

    static Server load(Context context, String id) throws Exception {
        String[] fields = store(context).getString(id, "").split("\\.");
        if (fields.length != 2) throw new java.io.IOException("Unknown server");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(fields[0], 0)));
        JSONObject json = new JSONObject(new String(cipher.doFinal(Base64.decode(fields[1], 0)),
                java.nio.charset.StandardCharsets.UTF_8));
        return new Server(id, json.getString("address"), json.getString("user"),
                json.getString("password"), json.getString("fingerprint"), json.optString("name"));
    }

    static List<String> ids(Context context) {
        return new ArrayList<>(store(context).getAll().keySet());
    }

    void remove(Context context) {
        store(context).edit().remove(id).apply();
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
