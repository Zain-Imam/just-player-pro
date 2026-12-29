package com.brouken.player.mpv;

import android.content.Context;
import android.view.Surface;

import dev.jdtech.mpv.MPVLib;

interface MpvBackend {
    void init();
    void destroy();
    void attachSurface(Surface surface);
    void detachSurface();
    void command(String[] args);
    int requestLogMessages(String level);
    int setOptionString(String key, String value);
    Integer getPropertyInt(String key);
    Double getPropertyDouble(String key);
    Boolean getPropertyBoolean(String key);
    String getPropertyString(String key);
    void setPropertyDouble(String key, double value);
    void setPropertyBoolean(String key, boolean value);
    void setPropertyString(String key, String value);
    void observeProperty(String key, int type);
    void addObserver(MPVLib.EventObserver observer);
    void removeObserver(MPVLib.EventObserver observer);
    void addLogObserver(MPVLib.LogObserver observer);
    void removeLogObserver(MPVLib.LogObserver observer);


    static MpvBackend bundled(Context context) {
        final MPVLib lib = MPVLib.create(context);
        return new MpvBackend() {
            @Override public void init() {
                lib.init();
            }
            @Override public void destroy() {
                lib.destroy();
            }
            @Override public void attachSurface(Surface surface) {
                lib.attachSurface(surface);
            }
            @Override public void detachSurface() {
                lib.detachSurface();
            }
            @Override public void command(String[] args) {
                lib.command(args);
            }
            @Override public int requestLogMessages(String level) {
                return lib.requestLogMessages(level);
            }
            @Override public int setOptionString(String key, String value) {
                return lib.setOptionString(key, value);
            }
            @Override public Integer getPropertyInt(String key) {
                return lib.getPropertyInt(key);
            }
            @Override public Double getPropertyDouble(String key) {
                return lib.getPropertyDouble(key);
            }
            @Override public Boolean getPropertyBoolean(String key) {
                return lib.getPropertyBoolean(key);
            }
            @Override public String getPropertyString(String key) {
                return lib.getPropertyString(key);
            }
            @Override public void setPropertyDouble(String key, double value) {
                lib.setPropertyDouble(key, value);
            }
            @Override public void setPropertyBoolean(String key, boolean value) {
                lib.setPropertyBoolean(key, value);
            }
            @Override public void setPropertyString(String key, String value) {
                lib.setPropertyString(key, value);
            }
            @Override public void observeProperty(String key, int type) {
                lib.observeProperty(key, type);
            }
            @Override public void addObserver(MPVLib.EventObserver observer) {
                lib.addObserver(observer);
            }
            @Override public void removeObserver(MPVLib.EventObserver observer) {
                lib.removeObserver(observer);
            }
            @Override public void addLogObserver(MPVLib.LogObserver observer) {
                lib.addLogObserver(observer);
            }
            @Override public void removeLogObserver(MPVLib.LogObserver observer) {
                lib.removeLogObserver(observer);
            }
        };
    }
}
