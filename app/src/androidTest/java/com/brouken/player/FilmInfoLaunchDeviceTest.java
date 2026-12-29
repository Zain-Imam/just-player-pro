package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

public class FilmInfoLaunchDeviceTest {
    @Test
    public void opensFilmInfoForAnUnidentifiedLocalVideo() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final File film = File.createTempFile("jpp-film-info-", ".mp4", context.getCacheDir());
        try {
            final Intent intent = new Intent(context, FilmInfoActivity.class)
                    .setDataAndType(Uri.fromFile(film), "video/mp4");
            try (ActivityScenario<FilmInfoActivity> screen = ActivityScenario.launch(intent)) {
                screen.onActivity(activity -> {
                    assertFalse(activity.isFinishing());
                    for (int id : new int[]{R.id.film_resume, R.id.film_start, R.id.film_cast_label,
                            R.id.film_ratings, R.id.film_confirm_change, R.id.film_change,
                            R.id.film_copy_link, R.id.film_forget}) {
                        assertNotNull(activity.findViewById(id));
                    }
                });
            }
        } finally {
            film.delete();
        }
    }
}
