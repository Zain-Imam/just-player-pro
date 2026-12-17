package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.EditText;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class HomeSearchDeviceTest {
    @Test
    public void onlineRecentsAppearInHomeSearch() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        final String history = preferences.getString("urlHistory", null);
        final Uri link = Uri.parse("https://example.invalid/jpp-search-fixture-5f19a.mp4");
        History.record(preferences, link, "video/mp4");
        History.markPlayed(preferences, link);
        History.setIdentified(preferences, link, null, "Fixture Harbour 5f19a");
        try (ActivityScenario<HomeActivity> scenario = ActivityScenario.launch(new Intent(context, HomeActivity.class))) {
            scenario.onActivity(home -> {
                home.findViewById(R.id.home_search_button).performClick();
                final EditText search = home.findViewById(R.id.home_search);
                search.setText("harbour 5f19a");
                final RecyclerView list = home.findViewById(R.id.home_list);
                assertEquals("The source header and matching online film", 2, list.getAdapter().getItemCount());
            });
        } finally {
            preferences.edit().putString("urlHistory", history).commit();
        }
    }

    @Test
    public void ordinaryLinksUseNormalClipboardPreviews() {
        org.junit.Assert.assertFalse(Clipboard.isProtectedLink(Uri.parse("https://example.invalid/film.mp4?quality=hd")));
        org.junit.Assert.assertTrue(Clipboard.isProtectedLink(Uri.parse("https://example.invalid/film.mp4?token=fixture")));
        org.junit.Assert.assertTrue(Clipboard.isProtectedLink(Uri.parse("https://user:password@example.invalid/film.mp4")));
    }
}
