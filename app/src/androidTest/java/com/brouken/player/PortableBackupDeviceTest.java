package com.brouken.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;

import java.util.Collections;
import java.util.EnumSet;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeNotNull;

public class PortableBackupDeviceTest {
    private static final String CROSS_FILE = "portable-cross-device-test.json";

    @Test
    public void protectedBackupCanMoveBetweenDevices() throws Exception {
        final String step = InstrumentationRegistry.getArguments().getString("crossBackup");
        assumeNotNull(step);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final char[] password = "cross-device test phrase".toCharArray();
        final String profileId = "b2597fdb-c3e9-41d1-9b47-51a644363165";
        final String fixture = InstrumentationRegistry.getArguments().getString(
                "backupTestUri", "https://cross-device.invalid/demo.mkv");
        final String key = "apiKeyBackupCrossDeviceTest";
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        try {
            if ("write".equals(step)) {
                final JSONObject document = new JSONObject(Backup.write(Collections.singletonMap(key, "test-key"),
                        EnumSet.of(Backup.Part.KEYS)));
                document.put("version", 2).put("positions", new JSONArray().put(new JSONObject()
                        .put("link", fixture).put("position", 9_500L).put("duration", 60_000L)));
                final JSONObject profile = new JSONObject().put("id", profileId)
                        .put("address", "https://cross-device.invalid/dav/").put("name", "Cross-device test")
                        .put("user", "test-user").put("password", "test-pass").put("fingerprint", "");
                document.put("network", new JSONObject().put("servers", new JSONArray().put(profile))
                        .put("favourites", new JSONArray()));
                try (java.io.FileOutputStream output = context.openFileOutput(CROSS_FILE, Context.MODE_PRIVATE)) {
                    output.write(BackupEncryption.seal(document, password)
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                return;
            }
            final String content;
            try (java.io.FileInputStream input = context.openFileInput(CROSS_FILE)) {
                final java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                final byte[] chunk = new byte[1024];
                int read;
                while ((read = input.read(chunk)) != -1) buffer.write(chunk, 0, read);
                content = buffer.toString("UTF-8");
            }
            final Backup.Preview preview = Backup.inspect(context,
                    BackupEncryption.open(new JSONObject(content), password), true);
            assertNotNull(preview);
            Backup.restore(context, preview);
            assertEquals("test-key", settings.getString(key, null));
            assertEquals(9_500L, Prefs.savedPosition(context, Uri.parse(fixture)));
            final Uri local = Uri.parse("content://" + context.getPackageName() + ".network/" + profileId + "/demo.mkv");
            assertEquals("https://cross-device.invalid/dav/demo.mkv",
                    com.brouken.player.network.NetworkProvider.addressOf(context, local).toString());
        } finally {
            java.util.Arrays.fill(password, '\0');
            if (!"write".equals(step)) {
                settings.edit().remove(key).commit();
                context.getSharedPreferences("network-servers", Context.MODE_PRIVATE).edit().remove(profileId).commit();
                context.deleteFile(CROSS_FILE);
            }
        }
    }

    @Test
    public void protectedBackupRestoresSettingsAndResumePosition() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final String key = "apiKeyBackupTest";
        final String credential = "fixture-" + UUID.randomUUID();
        final String prior = settings.getString(key, null);
        final Uri source = Uri.parse("https://example.invalid/backup-" + UUID.randomUUID() + ".mkv");
        final char[] password = "test backup phrase".toCharArray();
        try {
            settings.edit().putString(key, credential).commit();
            Prefs.restorePlayed(context, Collections.singletonList(
                    new Prefs.Played(source.toString(), 23_000L, 90_000L)));
            final Backup.Exported export = Backup.portable(context,
                    EnumSet.of(Backup.Part.KEYS, Backup.Part.HISTORY), password);
            assertFalse(export.contents.contains(credential));
            assertFalse(export.contents.contains(source.toString()));
            final JSONObject envelope = new JSONObject(export.contents);
            try {
                BackupEncryption.open(envelope, "wrong phrase".toCharArray());
                fail("The wrong passphrase opened a protected backup");
            } catch (javax.crypto.AEADBadTagException expected) {
                assertEquals(credential, settings.getString(key, null));
            }
            final Backup.Preview preview = Backup.inspect(context, BackupEncryption.open(envelope, password), true);
            assertNotNull(preview);
            assertFalse(preview.positions.isEmpty());
            settings.edit().remove(key).commit();
            Backup.restore(context, preview);
            assertEquals(credential, settings.getString(key, null));
            assertEquals(23_000L, Prefs.savedPosition(context, source));
        } finally {
            settings.edit().putString(key, prior).commit();
            java.util.Arrays.fill(password, '\0');
        }
    }
}
