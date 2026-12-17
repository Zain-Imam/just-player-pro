package com.brouken.player;

import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class BackupEncryption {
    private static final String MARK = "just-player-pro-encrypted-backup";
    private static final int ITERATIONS = 600_000;
    private static final byte[] AAD = (MARK + ":1").getBytes(StandardCharsets.UTF_8);

    private BackupEncryption() {}

    static boolean sealed(JSONObject document) {
        return MARK.equals(document.optString("format"));
    }

    static String seal(JSONObject document, char[] password) throws Exception {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[16];
        byte[] nonce = new byte[12];
        random.nextBytes(salt);
        random.nextBytes(nonce);
        Cipher cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce);
        byte[] plain = document.toString().getBytes(StandardCharsets.UTF_8);
        try {
            return new JSONObject().put("format", MARK).put("version", 1)
                    .put("salt", encode(salt)).put("iv", encode(nonce))
                    .put("data", encode(cipher.doFinal(plain))).toString();
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    static JSONObject open(JSONObject envelope, char[] password) throws Exception {
        if (!sealed(envelope) || envelope.getInt("version") != 1) {
            throw new java.io.IOException("Unknown backup format");
        }
        byte[] salt = decode(envelope.getString("salt"));
        byte[] nonce = decode(envelope.getString("iv"));
        if (salt.length != 16 || nonce.length != 12) throw new java.io.IOException("Invalid backup");
        Cipher cipher = cipher(Cipher.DECRYPT_MODE, password, salt, nonce);
        byte[] plain = cipher.doFinal(decode(envelope.getString("data")));
        try {
            return new JSONObject(new String(plain, StandardCharsets.UTF_8));
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    private static Cipher cipher(int mode, char[] password, byte[] salt, byte[] nonce) throws Exception {
        byte[] key = derive(password, salt);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(AAD);
            return cipher;
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static byte[] derive(char[] password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException olderAndroid) {
            return deriveWithMac(password, salt);
        } finally {
            spec.clearPassword();
        }
    }

    // Android 7.1 lacks the SHA-256 PBE provider. One HMAC block fills a 256-bit key.
    private static byte[] deriveWithMac(char[] password, byte[] salt) throws Exception {
        ByteBuffer encoded = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password));
        byte[] secret = new byte[encoded.remaining()];
        encoded.get(secret);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update(salt);
            byte[] block = mac.doFinal(new byte[]{0, 0, 0, 1});
            byte[] key = block.clone();
            try {
                byte[] next = new byte[block.length];
                for (int i = 1; i < ITERATIONS; i++) {
                    mac.update(block);
                    mac.doFinal(next, 0);
                    for (int j = 0; j < key.length; j++) key[j] ^= next[j];
                    System.arraycopy(next, 0, block, 0, block.length);
                }
                Arrays.fill(next, (byte) 0);
                return key;
            } finally {
                Arrays.fill(block, (byte) 0);
            }
        } finally {
            Arrays.fill(secret, (byte) 0);
            if (encoded.hasArray()) Arrays.fill(encoded.array(), (byte) 0);
        }
    }

    private static String encode(byte[] bytes) {
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
    }

    private static byte[] decode(String text) {
        return android.util.Base64.decode(text, android.util.Base64.NO_WRAP);
    }
}
