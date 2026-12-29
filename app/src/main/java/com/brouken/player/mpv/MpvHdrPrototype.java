package com.brouken.player.mpv;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.FeatureInfo;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.view.Display;

import androidx.preference.PreferenceManager;

import com.brouken.player.BuildConfig;

public final class MpvHdrPrototype {
    private static final int VULKAN_1_2 = (1 << 22) | (2 << 12);

    private MpvHdrPrototype() {}

    public static boolean isSupported(Context context) {
        return displayCapabilities(context) != null;
    }

    static boolean useOptionalEngine(Context context) {
        return !BuildConfig.MPV_HDR_PROTOTYPE && isSupported(context) && MpvHdrEngine.isInstalled(context)
                && PreferenceManager.getDefaultSharedPreferences(context).getBoolean("mpvHdrPrototype", false);
    }

    private static Display.HdrCapabilities displayCapabilities(Context context) {
        if ((!BuildConfig.MPV_HDR_PROTOTYPE && !MpvHdrEngine.isAvailable()) || Build.VERSION.SDK_INT < 29) return null;
        boolean vulkan = false;
        for (FeatureInfo feature : context.getPackageManager().getSystemAvailableFeatures()) {
            if ("android.hardware.vulkan.version".equals(feature.name) && feature.version >= VULKAN_1_2) {
                vulkan = true;
                break;
            }
        }
        if (!vulkan) return null;
        final DisplayManager manager = context.getSystemService(DisplayManager.class);
        final Display display = manager == null ? null : manager.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) return null;
        final Display.HdrCapabilities capabilities = display.getHdrCapabilities();
        for (int type : capabilities.getSupportedHdrTypes()) {
            if (type == Display.HdrCapabilities.HDR_TYPE_HDR10
                    || type == Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS) return capabilities;
        }
        return null;
    }

    static boolean apply(Context context, MpvBackend mpv) {
        final Display.HdrCapabilities capabilities = displayCapabilities(context);
        if (capabilities == null) return false;
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (!prefs.getBoolean("mpvHdrPrototype", false)) return false;

        mpv.setOptionString("vo", "gpu-next");
        mpv.setOptionString("gpu-api", "vulkan");
        mpv.setOptionString("gpu-context", "androidvk");

        final int brightness = Math.max(203, Math.min(500, prefs.getInt("mpvHdrPrototypeBrightness", 203)));
        mpv.setOptionString("sub-hdr-peak", Integer.toString(brightness));
        final String profile7 = prefs.getString("mpvHdrPrototypeProfile7", "auto");
        if ("hdr10".equals(profile7) || "p81".equals(profile7)) {
            mpv.setOptionString("demuxer-dovi-profile7", profile7);
        }
        final float peak = capabilities.getDesiredMaxLuminance();
        if (prefs.getBoolean("mpvHdrPrototypeToneMapping", false) && Float.isFinite(peak) && peak >= 203) {
            mpv.setOptionString("target-peak", Integer.toString(Math.round(Math.min(4000, peak))));
        }
        return true;
    }
}
