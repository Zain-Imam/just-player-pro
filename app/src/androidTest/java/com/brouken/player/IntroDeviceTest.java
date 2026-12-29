package com.brouken.player;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class IntroDeviceTest {
    @Test
    public void updatedCardsLeadToSettings() {
        final Instrumentation test = InstrumentationRegistry.getInstrumentation();
        final Context context = test.getTargetContext();
        final boolean wasSeen = !Intro.pending(context);
        final UiAutomation ui = test.getUiAutomation();
        final int[] cards = { R.string.intro_style_title, R.string.intro_folders_title, R.string.intro_network_title,
                R.string.intro_gestures_title, R.string.intro_holds_title, R.string.intro_settings_title };
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(Intro::show);
            for (int i = 0; i < cards.length; i++) {
                awaitText(ui, context.getString(cards[i]));
                if (i < cards.length - 1) {
                    assertTrue(awaitText(ui, context.getString(R.string.intro_next))
                            .performAction(AccessibilityNodeInfo.ACTION_CLICK));
                }
            }
            final Instrumentation.ActivityMonitor settings = test.addMonitor(SettingsActivity.class.getName(),
                    null, false);
            try {
                assertTrue(awaitText(ui, context.getString(R.string.intro_open_settings))
                        .performAction(AccessibilityNodeInfo.ACTION_CLICK));
                final Activity opened = settings.waitForActivityWithTimeout(15_000);
                assertNotNull("The last introduction card opens Settings", opened);
                assertTrue(!Intro.pending(context));
                test.runOnMainSync(opened::finish);
            } finally {
                test.removeMonitor(settings);
            }
        } finally {
            Intro.markSeen(context, wasSeen);
        }
    }

    private static AccessibilityNodeInfo awaitText(UiAutomation ui, String text) {
        final long limit = SystemClock.elapsedRealtime() + 4_000;
        do {
            final AccessibilityNodeInfo root = ui.getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo item : root.findAccessibilityNodeInfosByText(text)) {
                    if (item.getText() != null && text.equalsIgnoreCase(item.getText().toString())) return item;
                }
            }
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < limit);
        throw new AssertionError("Expected visible introduction text: " + text);
    }
}
