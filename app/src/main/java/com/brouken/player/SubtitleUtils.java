package com.brouken.player;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.fonts.FontStyle;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.view.accessibility.CaptioningManager;

import androidx.annotation.Nullable;
import androidx.documentfile.provider.DocumentFile;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.SubtitleView;

import com.brouken.player.osd.subtitle.SubtitleEdgeType;
import com.brouken.player.osd.subtitle.SubtitleTypeface;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SubtitleUtils {

    public static String getSubtitleMime(Uri uri) {
        return getSubtitleMime(uri.getPath());
    }

    // by real name; .sub, .txt and .mpl stay SubRip, the parsers tell them apart
    public static String getSubtitleMime(Context context, Uri uri) {
        if (PictureSubtitles.isPicture(context, uri)) {
            return PictureSubtitles.MIME;
        }
        return getSubtitleMime(PictureSubtitles.name(context, uri));
    }

    private static String getSubtitleMime(String path) {
        if (path.endsWith(".ssa") || path.endsWith(".ass")) {
            return MimeTypes.TEXT_SSA;
        } else if (path.endsWith(".vtt")) {
            return MimeTypes.TEXT_VTT;
        } else if (path.endsWith(".ttml") || path.endsWith(".xml") || path.endsWith(".dfxp")) {
            return MimeTypes.APPLICATION_TTML;
        } else if (path.toLowerCase(java.util.Locale.ROOT).endsWith(".smi")
                || path.toLowerCase(java.util.Locale.ROOT).endsWith(".sami")) {
            return com.brouken.player.subtitle.parser.SamiParser.MIME;
        } else {
            return MimeTypes.APPLICATION_SUBRIP;
        }
    }

    public static String getSubtitleLanguage(Uri uri) {
        final String path = uri.getPath().toLowerCase();

        if (path.endsWith(".srt")) {
            int last = path.lastIndexOf(".");
            int prev = last;

            for (int i = last; i >= 0; i--) {
                prev = path.indexOf(".", i);
                if (prev != last)
                    break;
            }

            int len = last - prev;

            if (len >= 2 && len <= 6) {
                return path.substring(prev + 1, last);
            }
        }

        return null;
    }

    public static DocumentFile findUriInScope(Context context, Uri scope, Uri uri) {
        DocumentFile treeUri = DocumentFile.fromTreeUri(context, scope);
        String[] trailScope = getTrailFromUri(scope);
        String[] trailVideo = getTrailFromUri(uri);

        for (int i = 0; i < trailVideo.length; i++) {
            if (i < trailScope.length) {
                if (!trailScope[i].equals(trailVideo[i]))
                    break;
            } else {
                treeUri = treeUri.findFile(trailVideo[i]);
                if (treeUri == null)
                    break;
            }
            if (i + 1 == trailVideo.length)
                return treeUri;
        }
        return null;
    }

    public static DocumentFile findDocInScope(DocumentFile scope, DocumentFile doc) {
        // a nameless document can match nothing, and the walk below reads every granted folder
        if (doc == null || scope == null || doc.getName() == null)
            return null;
        for (DocumentFile file : scope.listFiles()) {
            if (file.isDirectory()) {
                final DocumentFile ret = findDocInScope(file, doc);
                if (ret != null)
                    return ret;
            } else {
                // lastModified is zero when opened from Solid Explorer
                final String docName = doc.getName();
                final String fileName = file.getName();
                if (docName == null || fileName == null) {
                    continue;
                }
                if (doc.length() == file.length() && docName.equals(fileName)) {
                    return file;
                }
            }
        }
        return null;
    }

    public static String getTrailPathFromUri(Uri uri) {
        String path = uri.getPath();
        String[] array = path.split(":");
        if (array.length > 1) {
            return array[array.length - 1];
        } else {
            return path;
        }
    }

    public static String[] getTrailFromUri(Uri uri) {
        if ("org.courville.nova.provider".equals(uri.getHost()) && ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            String path = uri.getPath();
            if (path.startsWith("/external_files/")) {
                return path.substring("/external_files/".length()).split("/");
            }
        }
        return getTrailPathFromUri(uri).split("/");
    }

    private static String getFileBaseName(String name) {
        if (name.indexOf(".") > 0)
            return name.substring(0, name.lastIndexOf("."));
        return name;
    }

    public static DocumentFile findSubtitle(DocumentFile video) {
        DocumentFile dir = video.getParentFile();
        return findSubtitle(video, dir);
    }

    public static DocumentFile findSubtitle(DocumentFile video, DocumentFile dir) {
        String videoName = getFileBaseName(video.getName());
        int videoFiles = 0;

        if (dir == null || !dir.isDirectory())
            return null;

        List<DocumentFile> candidates = new ArrayList<>();

        for (DocumentFile file : dir.listFiles()) {
            final String fileName = file.getName();
            if (fileName != null && fileName.startsWith("."))
                continue;
            if (isSubtitleFile(file))
                candidates.add(file);
            if (isVideoFile(file))
                videoFiles++;
        }

        DocumentFile suffixed = null;
        for (final DocumentFile candidate : candidates) {
            final String name = candidate.getName();
            if (videoName.equalsIgnoreCase(getFileBaseName(name))) {
                return candidate;
            }
            if (matchesSubtitleName(videoName, name) && suffixed == null) {
                suffixed = candidate;
            }
        }
        return suffixed != null ? suffixed
                : videoFiles == 1 && candidates.size() == 1 ? candidates.get(0) : null;
    }

    private static boolean matchesSubtitleName(final String videoName, final String subtitleName) {
        return subtitleName.regionMatches(true, 0, videoName + '.', 0, videoName.length() + 1);
    }

    @Nullable
    public static Uri findBeside(Context context, @Nullable Uri video) {
        if (video == null) {
            return null;
        }
        if (ContentResolver.SCHEME_FILE.equals(video.getScheme()) && video.getPath() != null) {
            final Uri beside = findReadableBeside(video.getPath());
            if (beside != null) {
                return beside;
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        final ContentResolver resolver = context.getContentResolver();
        final Uri files = android.provider.MediaStore.Files.getContentUri("external");
        final String[] place = {android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                android.provider.MediaStore.MediaColumns.DATA,
                android.provider.MediaStore.MediaColumns.VOLUME_NAME};
        try {
            String folder = null;
            String name = null;
            String volume = null;
            android.database.Cursor cursor;
            if (android.provider.MediaStore.AUTHORITY.equals(video.getAuthority())) {
                cursor = resolver.query(video, place, null, null, null);
            } else if (ContentResolver.SCHEME_FILE.equals(video.getScheme())) {
                // the library keeps /storage/emulated/0/..., a link may say /sdcard/...
                String real = video.getPath();
                try {
                    real = new File(video.getPath()).getCanonicalPath();
                } catch (Exception ignored) {
                    // the path as given
                }
                cursor = resolver.query(files, place, android.provider.MediaStore.MediaColumns.DATA + " IN (?, ?)",
                        new String[]{video.getPath(), real}, null);
            } else {
                // another app's own link: matched by name and size, as only one file is both
                String shown = null;
                long size = -1;
                try (android.database.Cursor about = resolver.query(video, new String[]{
                        android.provider.OpenableColumns.DISPLAY_NAME,
                        android.provider.OpenableColumns.SIZE}, null, null, null)) {
                    if (about != null && about.moveToFirst()) {
                        shown = about.getString(0);
                        size = about.isNull(1) ? -1 : about.getLong(1);
                    }
                }
                if (shown == null || size <= 0) {
                    return null;
                }
                cursor = resolver.query(files, place, android.provider.MediaStore.MediaColumns.DISPLAY_NAME
                                + "=? AND " + android.provider.MediaStore.MediaColumns.SIZE + "=?",
                        new String[]{shown, String.valueOf(size)}, null);
            }
            if (cursor == null) {
                return null;
            }
            try {
                if (cursor.getCount() == 1 && cursor.moveToFirst()) {
                    folder = cursor.getString(0);
                    name = cursor.getString(1);
                    final Uri beside = findReadableBeside(cursor.getString(2));
                    if (beside != null) {
                        return beside;
                    }
                    volume = cursor.getString(3);
                }
            } finally {
                cursor.close();
            }
            if (folder == null || name == null) {
                return null;
            }

            final String videoName = getFileBaseName(name);
            final Uri volumeFiles = volume == null ? files : android.provider.MediaStore.Files.getContentUri(volume);
            Uri single = null;
            Uri suffixed = null;
            int subtitles = 0;
            int videos = 0;
            try (android.database.Cursor here = resolver.query(volumeFiles, new String[]{
                            android.provider.MediaStore.MediaColumns._ID,
                            android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                            android.provider.MediaStore.MediaColumns.MIME_TYPE},
                    android.provider.MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[]{folder}, null)) {
                if (here == null) {
                    return null;
                }
                while (here.moveToNext()) {
                    final String file = here.getString(1);
                    final String mime = here.getString(2);
                    if (file == null || file.startsWith(".")) {
                        continue;
                    }
                    if (mime != null && mime.startsWith("video/")) {
                        videos++;
                        continue;
                    }
                    if (!SubtitleFiles.hasSubtitleExtension(file)) {
                        continue;
                    }
                    final Uri subtitle = android.content.ContentUris.withAppendedId(volumeFiles, here.getLong(0));
                    if (videoName.equalsIgnoreCase(getFileBaseName(file)) && Utils.fileExists(context, subtitle)) {
                        return subtitle;
                    }
                    if (matchesSubtitleName(videoName, file) && suffixed == null) {
                        suffixed = subtitle;
                    }
                    subtitles++;
                    single = subtitle;
                }
            }
            if (suffixed != null && Utils.fileExists(context, suffixed)) {
                return suffixed;
            }
            if (videos == 1 && subtitles == 1 && single != null && Utils.fileExists(context, single)) {
                return single;
            }
        } catch (Exception e) {
            Log.d(Utils.TAG, "No subtitle found beside the video: " + e);
        }
        return null;
    }

    @Nullable
    private static Uri findReadableBeside(@Nullable final String path) {
        if (path == null) {
            return null;
        }
        final File video = new File(path);
        final File folder = video.getParentFile();
        if (folder == null) {
            return null;
        }
        final String base = getFileBaseName(video.getName());
        final File[] siblings = folder.listFiles((dir, name) -> matchesSubtitleName(base, name)
                && SubtitleFiles.hasSubtitleExtension(name));
        if (siblings == null) {
            return null;
        }
        File suffixed = null;
        for (final File sibling : siblings) {
            if (sibling.isFile() && sibling.canRead()) {
                if (base.equalsIgnoreCase(getFileBaseName(sibling.getName()))) {
                    return Uri.fromFile(sibling);
                }
                if (suffixed == null) {
                    suffixed = sibling;
                }
            }
        }
        return suffixed != null ? Uri.fromFile(suffixed) : null;
    }

    static List<Uri> subtitleFilesBeside(final Context context, final Uri video) {
        final List<Uri> subtitles = new ArrayList<>();
        final Uri first = findBeside(context, video);
        if (first == null) return subtitles;
        subtitles.add(first);
        if (!ContentResolver.SCHEME_FILE.equals(first.getScheme()) || first.getPath() == null) {
            return subtitles;
        }
        final String name = Utils.getFileName(context, video, true);
        final File parent = new File(first.getPath()).getParentFile();
        if (parent == null || name == null) return subtitles;
        final String base = getFileBaseName(name);
        final File[] siblings = parent.listFiles((dir, file) -> matchesSubtitleName(base, file)
                && SubtitleFiles.hasSubtitleExtension(file));
        if (siblings == null) return subtitles;
        Arrays.sort(siblings);
        for (final File sibling : siblings) {
            final Uri candidate = Uri.fromFile(sibling);
            if (!candidate.equals(first) && sibling.isFile() && sibling.canRead()) subtitles.add(candidate);
        }
        return subtitles;
    }

    public static DocumentFile findNext(DocumentFile video) {
        DocumentFile dir = video.getParentFile();
        return findNext(video, dir);
    }

    public static DocumentFile findNext(DocumentFile video, DocumentFile dir) {
        if (dir == null) {
            return null;
        }

        try {
            DocumentFile[] list = dir.listFiles();
            Arrays.sort(list, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

            final String videoName = video.getName();
            boolean matchFound = false;

            for (DocumentFile file : list) {
                if (file.getName().equals(videoName)) {
                    matchFound = true;
                } else if (matchFound) {
                    if (isVideoFile(file)) {
                        return file;
                    }
                }
            }
        } catch (NullPointerException e) {
            e.printStackTrace();
        }

        return null;
    }

    public static boolean isVideoFile(DocumentFile file) {
        return file.isFile() && file.getType().startsWith("video/");
    }

    public static boolean isSubtitleFile(DocumentFile file) {
        if (!file.isFile())
            return false;
        final String name = file.getName().toLowerCase();
        return name.endsWith(".srt") || name.endsWith(".ssa") || name.endsWith(".ass")
                || name.endsWith(".vtt") || name.endsWith(".ttml");
    }

    public static boolean isSubtitle(Uri uri, String mimeType) {
        if (mimeType != null) {
            for (String mime : Utils.supportedMimeTypesSubtitle) {
                if (mimeType.equals(mime)) {
                    return true;
                }
            }
            if (mimeType.equals("text/plain") || mimeType.equals("text/x-ssa") || mimeType.equals("application/octet-stream") ||
                    mimeType.equals("application/ass") || mimeType.equals("application/ssa") || mimeType.equals("application/vtt")) {
                return true;
            }
        }
        if (uri != null) {
            if (Utils.isSupportedNetworkUri(uri)) {
                String path = uri.getPath();
                if (path != null) {
                    path = path.toLowerCase();
                    for (String extension : Utils.supportedExtensionsSubtitle) {
                        if (path.endsWith("." + extension)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static final java.util.concurrent.ExecutorService PRUNER = Background.pool("subtitle-prune", 1);

    // deletes only unreferenced subtitle copies; the cache also holds mpv's CA bundle
    public static void clearCache(Context context) {
        clearCache(context, java.util.Collections.emptyList());
    }

    public static void clearCache(Context context, java.util.Collection<Uri> extraInUse) {
        try {
            // in use: the caller's list, the last film's subtitles, every remembered launch
            final java.util.List<Uri> inUse = new java.util.ArrayList<>(extraInUse);
            final android.content.SharedPreferences preferences =
                    androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
            inUse.addAll(LaunchMemory.subtitleFiles(preferences));
            try {
                final String stored = preferences.getString("subtitleUris", null);
                if (stored != null) {
                    final org.json.JSONArray array = new org.json.JSONArray(stored);
                    for (int i = 0; i < array.length(); i++) {
                        inUse.add(Uri.parse(array.optString(i, "")));
                    }
                }
            } catch (org.json.JSONException ignored) {
                // unreadable list: the age rule in prune still applies
            }
            final java.util.Set<String> keep = new java.util.HashSet<>();
            for (Uri uri : inUse) {
                if (uri != null && uri.getPath() != null) {
                    keep.add(new File(uri.getPath()).getAbsolutePath());
                }
            }
            final File[] loose = context.getCacheDir().listFiles();
            if (loose != null) {
                for (File file : loose) {
                    if (file.isFile() && SubtitleFiles.hasSubtitleExtension(file.getName())
                            && !keep.contains(file.getAbsolutePath())) {
                        file.delete();
                    }
                }
            }
            // a folder walk, slow on a busy device; it keeps anything recent, so it can wait
            final Context app = context.getApplicationContext();
            PRUNER.execute(Background.safely(() -> SubtitleFiles.prune(app, inUse)));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static MediaItem.SubtitleConfiguration buildSubtitle(Context context, Uri uri, String subtitleName, boolean selected) {
        return buildSubtitle(context, uri, subtitleName, null, selected);
    }

    // language from the launching app when given; cache file names carry none
    public static MediaItem.SubtitleConfiguration buildSubtitle(Context context, Uri uri, String subtitleName, String language, boolean selected) {
        final String subtitleMime = SubtitleUtils.getSubtitleMime(context, uri);
        final String subtitleLanguage = language == null || language.trim().isEmpty()
                ? SubtitleUtils.getSubtitleLanguage(uri)
                : language.trim();
        // labelled by the rule both engines share
        subtitleName = SubtitleNames.label(context, uri, subtitleName, subtitleLanguage);

        MediaItem.SubtitleConfiguration.Builder subtitleConfigurationBuilder = new MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(subtitleMime)
                .setLanguage(subtitleLanguage)
                .setRoleFlags(C.ROLE_FLAG_SUBTITLE)
                .setLabel(subtitleName)
                .setId(subtitleTrackId(uri));
        if (selected) {
            subtitleConfigurationBuilder.setSelectionFlags(C.SELECTION_FLAG_DEFAULT);
        }
        return subtitleConfigurationBuilder.build();
    }

    @Nullable
    public static String subtitleTrackId(@Nullable final Uri uri) {
        if (uri == null) {
            return null;
        }
        return "sidecar-" + java.util.UUID.nameUUIDFromBytes(
                uri.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static boolean matchesSubtitleTrackId(@Nullable final String formatId, final String subtitleId) {
        return formatId != null && (formatId.equals(subtitleId) || formatId.endsWith(":" + subtitleId));
    }

    public static void updateFractionalTextSize(SubtitleView subtitleView, CaptioningManager captioningManager, Prefs prefs) {
        float fontScale = captioningManager.getFontScale();
        int subtitleSize = prefs.subtitleSize;
        float fractionalTextSize = (SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * fontScale) + (subtitleSize * 0.001f);
        subtitleView.setFractionalTextSize(fractionalTextSize);
    }

    public static @CaptionStyleCompat.EdgeType int getSubtitleEdgeType(SubtitleEdgeType subtitleEdgeType, CaptioningManager.CaptionStyle captionStyle) {
        switch (subtitleEdgeType) {
            case Default:
                return captionStyle != null && captionStyle.hasEdgeType() ? captionStyle.edgeType : CaptionStyleCompat.EDGE_TYPE_OUTLINE;
            case None:
                return CaptionStyleCompat.EDGE_TYPE_NONE;
            case Outline:
            case OutlineShadow:
                return CaptionStyleCompat.EDGE_TYPE_OUTLINE;
            case DropShadow:
                return CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW;
            case Raised:
                return CaptionStyleCompat.EDGE_TYPE_RAISED;
            case Depressed:
                return CaptionStyleCompat.EDGE_TYPE_DEPRESSED;
            default:
                throw new IllegalArgumentException("Unknown subtitleEdgeType: " + subtitleEdgeType);
        }
    }

    @Nullable
    public static Typeface loadCustomSubtitleTypeface(Context context, Prefs prefs) {
        if (!prefs.subtitleCustomFontEnabled) return null;
        File fontFile = new File(new File(context.getFilesDir(), Prefs.SUBTITLE_CUSTOM_FONT_DIR), Prefs.SUBTITLE_CUSTOM_FONT_FILE_NAME);
        if (!fontFile.exists()) return null;
        try {
            return Typeface.createFromFile(fontFile);
        } catch (RuntimeException e) {
            Log.w(Utils.TAG, e);
            return null;
        }
    }

    @SuppressLint("InlinedApi")
    public static Typeface getSubtitleTypeface(SubtitleTypeface subtitleTypeface, CaptionStyleCompat userCaptionStyle, @Nullable Typeface customTypeface) {
        Typeface userTypeface = customTypeface != null ? customTypeface :
                (userCaptionStyle.typeface != null ? userCaptionStyle.typeface : Typeface.DEFAULT);
        switch (subtitleTypeface) {
            case Regular:
                return Typeface.create(userTypeface, Typeface.NORMAL);
            case Medium:
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    return Typeface.create(userTypeface, FontStyle.FONT_WEIGHT_MEDIUM, false);
                } else {
                    return Typeface.create(userTypeface, Typeface.NORMAL);
                }
            case Bold:
                return Typeface.create(userTypeface, Typeface.BOLD);
            default:
                throw new IllegalArgumentException("Unknown subtitleTypeface: " + subtitleTypeface);
        }
    }
}
