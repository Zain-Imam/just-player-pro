package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.WindowManager;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class PlaybackBrightnessDeviceTest {
    @Test
    public void tvUsesSystemBrightnessAndPhoneKeepsItsBrightnessControl() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String legacy = "brightnessPercent";
        final boolean tv = Utils.isTvBox(context);
        final int oldLegacy = prefs.getInt(legacy, Integer.MIN_VALUE);
        prefs.edit().putInt(legacy, 0).commit();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                final float expected = tv ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : .01f;
                assertEquals(expected, activity.getWindow().getAttributes().screenBrightness, .001f);
                if (tv) {
                    assertNull(activity.mBrightnessControl);
                } else {
                    activity.mBrightnessControl.setLevel(60);
                    assertEquals(.6f, activity.getWindow().getAttributes().screenBrightness, .001f);
                    activity.mBrightnessControl.setLevel(-1);
                    assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                            activity.getWindow().getAttributes().screenBrightness, .001f);
                }
            });
        } finally {
            final SharedPreferences.Editor restore = prefs.edit();
            if (oldLegacy == Integer.MIN_VALUE) restore.remove(legacy);
            else restore.putInt(legacy, oldLegacy);
            restore.commit();
        }
    }
}
