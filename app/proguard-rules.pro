# private fields read by reflection; R8 would rename them in release builds
-keepclassmembers class androidx.media3.ui.DefaultTimeBar {
    private android.graphics.Rect seekBounds;
    private android.graphics.Rect progressBar;
    private android.graphics.Rect bufferedBar;
    private android.graphics.Rect scrubberBar;
}
-keepclassmembers class androidx.media3.exoplayer.text.TextRenderer {
    private long lastRendererPositionUs;
    private void clearOutput();
}
-keepclassmembers class androidx.media3.ui.PlayerControlView {
    private androidx.media3.ui.TrackNameProvider trackNameProvider;
    private android.graphics.drawable.Drawable playButtonDrawable;
    private android.graphics.drawable.Drawable pauseButtonDrawable;
}

# The network clients select SSH algorithms and FTP parsers by class name.
-dontwarn org.slf4j.impl.StaticLoggerBinder
-keep class com.jcraft.jsch.jce.** { public <init>(); }
-keep class com.jcraft.jsch.bc.** { public <init>(); }
-keep class com.jcraft.jsch.** extends com.jcraft.jsch.KeyExchange { public <init>(); }
-keep class com.jcraft.jsch.UserAuthNone { <init>(); }
-keep class com.jcraft.jsch.UserAuthPassword { <init>(); }
-keep class com.jcraft.jsch.UserAuthKeyboardInteractive { <init>(); }
-keep class com.jcraft.jsch.DHG* { public <init>(); }
-keep class org.apache.commons.net.ftp.parser.** { public <init>(...); }

# mpv calls back into the binding from its own threads by name.
-keep class dev.jdtech.mpv.MPVLib { *; }
-keep interface dev.jdtech.mpv.MPVLib$* { *; }
-keep interface com.brouken.player.mpv.MpvBackend { *; }

# Settings pages are named in res/xml/settings_headers.xml (app:fragment) and made by name
-keep class com.brouken.player.SettingsActivity$SettingsFragment { public <init>(); }
