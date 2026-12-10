package com.brouken.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeNotNull;

public class PlaybackRecoveryDeviceTest {
    @Test
    public void launcherRecoversWithoutClearingSettings() {
        final String step = InstrumentationRegistry.getArguments().getString("recoveryStep");
        assumeNotNull(step);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final SharedPreferences saved = context.getSharedPreferences("recovery-test-state", Context.MODE_PRIVATE);
        final SharedPreferences recovery = context.getSharedPreferences("playback-recovery", Context.MODE_PRIVATE);
        if ("seed".equals(step)) {
            final Uri uri = Uri.parse("https://example.invalid/interrupted.mkv");
            saved.edit().putString("startOn", settings.getString("startOn", null))
                    .putString("mediaUri", settings.getString("mediaUri", null))
                    .putString("active", recovery.getString("active", null)).commit();
            settings.edit().putString("startOn", "player")
                    .putString("mediaUri", uri.toString())
                    .putString("recoveryTestKey", "keep").commit();
            PlaybackRecovery.begin(context, this, uri);
            return;
        }
        final Intent launch = new Intent(context, HomeActivity.class).setAction(Intent.ACTION_MAIN);
        try (ActivityScenario<HomeActivity> screen = ActivityScenario.launch(launch)) {
            screen.onActivity(activity -> assertNotNull(activity.findViewById(R.id.home_list)));
            assertEquals("keep", settings.getString("recoveryTestKey", null));
            assertEquals("player", settings.getString("startOn", null));
        } finally {
            settings.edit().remove("recoveryTestKey").putString("mediaUri", saved.getString("mediaUri", null))
                    .putString("startOn", saved.getString("startOn", null)).commit();
            recovery.edit().putString("active", saved.getString("active", null)).commit();
            saved.edit().clear().commit();
        }
    }
}
