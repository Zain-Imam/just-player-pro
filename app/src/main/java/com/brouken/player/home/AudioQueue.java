package com.brouken.player.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Keep one shuffled order so Previous and Next traverse the same sequence.
public final class AudioQueue {

    private final List<Uri> tracks;
    private List<Uri> order;

    private AudioQueue(final List<Uri> tracks) {
        this.tracks = tracks;
        order = tracks;
    }

    public static AudioQueue load(final Context context, final String folder) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final List<Library.Video> songs = Library.inFolder(Library.songs(context), folder);
        Sort.apply(songs, Sort.videos(prefs), Sort.videosReversed(prefs));
        final List<Uri> tracks = new ArrayList<>(songs.size());
        for (final Library.Video song : songs) {
            tracks.add(song.uri);
        }
        return new AudioQueue(tracks);
    }

    public boolean contains(final Uri uri) {
        return tracks.contains(uri);
    }

    public boolean canShuffle() {
        return tracks.size() > 1;
    }

    public boolean shuffled() {
        return order != tracks;
    }

    public void setShuffle(final boolean on, final Uri current) {
        if (!on) {
            order = tracks;
        } else if (canShuffle() && contains(current)) {
            order = new ArrayList<>(tracks);
            order.remove(current);
            Collections.shuffle(order);
            order.add(0, current);
        }
    }

    public Neighbours.Either around(final Uri current) {
        final int at = order.indexOf(current);
        if (at < 0) {
            return Neighbours.none();
        }
        return Neighbours.between(at > 0 ? order.get(at - 1) : null,
                at + 1 < order.size() ? order.get(at + 1) : null);
    }
}
