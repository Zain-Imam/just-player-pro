package com.brouken.player.mpv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;

import androidx.preference.PreferenceManager;

import com.brouken.player.BuildConfig;
import com.brouken.player.online.Http;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import dalvik.system.DexClassLoader;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class MpvHdrEngine {
    private static final String VERSION = "1.1.11.8-1";
    private static final String DOWNLOAD = "https://github.com/Zain-Imam/just-player-pro-runtime/releases/download/"
            + "mpv-hdr-" + VERSION + "/jpp-mpv-hdr-" + VERSION + "-";
    private static final Pack PACK = currentPack();
    private static final String ARCHIVE = "download.zip";
    private static final String BINDING = "dev.jdtech.mpv.MPVLib";
    private static final String DEX = "engine.dex";
    private static final String SWITCH = "mpvHdrPrototype";
    private static final String STARTING = "starting";
    private static final long MAX_BYTES = 200L * 1024 * 1024;
    private static final String[] FILES = {
            DEX, "libmpv.so", "libplayer.so", "libffmpeg.so", "libc++_shared.so"
    };
    private static Class<?> binding;

    private MpvHdrEngine() {}

    private static final class Pack {
        final String abi;
        final String sha;
        final long bytes;
        final int installedMegabytes;

        Pack(String abi, String sha, long bytes, int installedMegabytes) {
            this.abi = abi;
            this.sha = sha;
            this.bytes = bytes;
            this.installedMegabytes = installedMegabytes;
        }
    }

    private static Pack currentPack() {
        if (Build.VERSION.SDK_INT < 29) return null;
        String abi = BuildConfig.NATIVE_ABI;
        if (abi.isEmpty()) {
            final String[] abis = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
            if (abis.length == 0) return null;
            abi = abis[0];
        }
        switch (abi) {
            case "arm64-v8a":
                return new Pack(abi, "85a40383aaeacb7c2630b15511746e42e978e38dd0d1bd7918067a91c208323a",
                        55_667_123, 167);
            case "armeabi-v7a":
                return new Pack(abi, "22673fed770beed142d3fd98e1c03ae2c11629fcbb9bf74fdf7ec1d8126685d9",
                        53_777_353, 144);
            case "x86":
                // The 32-bit Intel wrapper and C++ runtime use 4 KB ELF alignment.
                if (Os.sysconf(OsConstants._SC_PAGESIZE) != 4096) return null;
                return new Pack(abi, "0e128172e019068cf5fa95082bee3918e78bc583e7ca1ec74f524efcc7b0450a",
                        56_313_106, 150);
            case "x86_64":
                return new Pack(abi, "8a2e5de37ba1e45b3bbfd3a4fd7f7c920f690b5ef05ced84b66037e8367eb287",
                        59_302_720, 178);
            default:
                return null;
        }
    }

    public static boolean isAvailable() {
        return !BuildConfig.MPV_HDR_PROTOTYPE && PACK != null;
    }

    public static int downloadMegabytes() {
        return PACK == null ? 0 : (int) Math.round(PACK.bytes / 1_000_000.0);
    }

    public static int installedMegabytes() {
        return PACK == null ? 0 : PACK.installedMegabytes;
    }

    private static File directory(Context context, boolean staging) {
        return new File(context.getNoBackupFilesDir(), "mpv-hdr-" + PACK.sha
                + (staging ? "-staging" : ""));
    }

    public static boolean isInstalled(Context context) {
        if (!isAvailable()) return false;
        final File directory = directory(context, false);
        for (String name : FILES) {
            if (!new File(directory, name).isFile()) return false;
        }
        return true;
    }

    public static synchronized void install(Context context, IntConsumer progress) throws IOException {
        if (!isAvailable()) throw new IOException("HDR engine is unavailable");
        if (isInstalled(context)) return;
        final File staging = directory(context, true);
        final byte[] buffer = new byte[64 * 1024];
        clear(staging);
        if (!staging.mkdir()) throw new IOException("Could not stage HDR engine");
        try {
            final File archive = new File(staging, ARCHIVE);
            download(archive, buffer, progress);
            long total = 0;
            try (ZipInputStream zip = new ZipInputStream(new FileInputStream(archive))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    final String name = entry.getName();
                    if (entry.isDirectory() || !Arrays.asList(FILES).contains(name)) {
                        throw new IOException("Unexpected engine package entry");
                    }
                    final File file = new File(staging, name);
                    if (!file.createNewFile()) throw new IOException("Duplicate engine package entry");
                    try (FileOutputStream output = new FileOutputStream(file)) {
                        if (!file.setReadOnly()) throw new IOException("Could not protect engine file");
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            total += count;
                            if (total > MAX_BYTES) throw new IOException("Engine package is too large");
                            output.write(buffer, 0, count);
                        }
                    }
                }
            }
            for (String name : FILES) {
                if (new File(staging, name).length() == 0) throw new IOException("Incomplete HDR engine");
            }
            if (!archive.delete()) throw new IOException("Could not remove HDR download");
            final File destination = directory(context, false);
            clear(destination);
            if (!staging.renameTo(destination)) throw new IOException("Could not install HDR engine");
        } finally {
            clear(staging);
        }
    }

    private static void download(File archive, byte[] buffer, IntConsumer progress) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
        final Request request = new Request.Builder().url(DOWNLOAD + PACK.abi + ".zip").build();
        try (Response response = Http.client().newBuilder()
                .followSslRedirects(false)
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.MINUTES)
                .build().newCall(request).execute()) {
            final ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("HDR engine download failed (" + response.code() + ")");
            }
            if (body.contentLength() != -1 && body.contentLength() != PACK.bytes) {
                throw new IOException("Unexpected HDR engine download size");
            }
            long total = 0;
            int last = -1;
            try (InputStream input = body.byteStream(); FileOutputStream output = new FileOutputStream(archive)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > PACK.bytes) throw new IOException("HDR engine download is too large");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                    final int percent = (int) (total * 100 / PACK.bytes);
                    if (progress != null && percent != last) {
                        progress.accept(percent);
                        last = percent;
                    }
                }
            }
            if (total != PACK.bytes) throw new IOException("Incomplete HDR engine download");
        }
        final byte[] hash = digest.digest();
        for (int i = 0; i < hash.length; i++) {
            final int offset = i * 2;
            if ((hash[i] & 0xff) != Integer.parseInt(PACK.sha.substring(offset, offset + 2), 16)) {
                throw new IOException("HDR engine package failed verification");
            }
        }
    }

    public static synchronized void remove(Context context) throws IOException {
        if (!isAvailable()) return;
        disable(context);
        clear(directory(context, false));
        clear(directory(context, true));
    }

    private static void clear(File directory) throws IOException {
        if (!directory.exists()) return;
        for (String name : FILES) {
            final File file = new File(directory, name);
            if (file.exists() && !file.delete()) throw new IOException("Could not remove engine file");
        }
        final File archive = new File(directory, ARCHIVE);
        if (archive.exists() && !archive.delete()) throw new IOException("Could not remove HDR download");
        // ART creates an oat directory beside the private DEX, even with a separate code cache.
        clearCodeCache(new File(directory, "oat"));
        if (!directory.delete()) throw new IOException("Could not remove engine directory");
    }

    private static void clearCodeCache(File file) throws IOException {
        if (!file.exists()) return;
        if (file.getCanonicalFile().equals(new File(file.getParentFile().getCanonicalFile(), file.getName()))
                && file.isDirectory()) {
            final File[] children = file.listFiles();
            if (children == null) throw new IOException("Could not read engine code cache");
            for (File child : children) clearCodeCache(child);
        }
        if (!file.delete()) throw new IOException("Could not remove engine code cache");
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("mpv_hdr_engine", Context.MODE_PRIVATE);
    }

    public static void recoverStartup(Context context) {
        if (isAvailable() && state(context).getBoolean(STARTING, false)) disable(context);
    }

    static void ready(Context context) {
        state(context).edit().remove(STARTING).apply();
    }

    static void disable(Context context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(SWITCH, false).commit();
        ready(context);
    }

    static synchronized MpvBackend open(Context context) {
        if (!isInstalled(context) || !state(context).edit().putBoolean(STARTING, true).commit()) {
            throw new IllegalStateException("HDR engine is unavailable");
        }
        try {
            if (binding == null) {
                final File directory = directory(context, false);
                binding = new EngineLoader(directory, context).loadClass(BINDING);
            }
            final Object engine = invoke(binding.getMethod("create", Context.class), null, context);
            return bridge(engine);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static MpvBackend bridge(Object engine) throws ClassNotFoundException, NoSuchMethodException {
        final ClassLoader loader = binding.getClassLoader();
        final Map<Method, Method> methods = new HashMap<>();
        for (Method method : MpvBackend.class.getMethods()) {
            if (method.getDeclaringClass() != MpvBackend.class || java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            final Class<?>[] parameters = method.getParameterTypes();
            if (isObserver(parameters)) parameters[0] = loader.loadClass(parameters[0].getName());
            methods.put(method, binding.getMethod(method.getName(), parameters));
        }
        final Map<Class<?>, Map<Object, Object>> observers = new HashMap<>();
        return (MpvBackend) Proxy.newProxyInstance(MpvBackend.class.getClassLoader(), new Class<?>[]{MpvBackend.class},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
                    final Method nativeMethod = methods.get(method);
                    final Class<?>[] parameters = method.getParameterTypes();
                    if (!isObserver(parameters)) return invoke(nativeMethod, engine, args);
                    final Object observer = args[0];
                    final Class<?> callback = nativeMethod.getParameterTypes()[0];
                    synchronized (observers) {
                        final Map<Object, Object> registrations =
                                observers.computeIfAbsent(callback, key -> new IdentityHashMap<>());
                        if (method.getName().startsWith("remove")) {
                            final Object registered = registrations.remove(observer);
                            if (registered == null) return null;
                            return invoke(nativeMethod, engine, registered);
                        }
                        final Object registered = registrations.computeIfAbsent(observer,
                                key -> Proxy.newProxyInstance(loader, new Class<?>[]{callback},
                                        (instance, called, values) -> {
                                            if (called.getDeclaringClass() == Object.class) {
                                                return objectMethod(instance, called, values);
                                            }
                                            return invoke(parameters[0].getMethod(called.getName(),
                                                    called.getParameterTypes()), key, values);
                                        }));
                        return invoke(nativeMethod, engine, registered);
                    }
                });
    }

    private static boolean isObserver(Class<?>[] parameters) {
        return parameters.length == 1 && parameters[0].getName().startsWith(BINDING + "$");
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "equals": return proxy == args[0];
            case "hashCode": return System.identityHashCode(proxy);
            default: return proxy.getClass().getName();
        }
    }

    private static Object invoke(Method method, Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            final Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class EngineLoader extends DexClassLoader {
        EngineLoader(File directory, Context context) {
            super(new File(directory, DEX).getPath(), context.getCodeCacheDir().getPath(), directory.getPath(),
                    MpvHdrEngine.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("dev.jdtech.mpv.") && !name.startsWith("kotlin.")) {
                return super.loadClass(name, resolve);
            }
            Class<?> type = findLoadedClass(name);
            if (type == null) type = findClass(name);
            if (resolve) resolveClass(type);
            return type;
        }
    }
}
