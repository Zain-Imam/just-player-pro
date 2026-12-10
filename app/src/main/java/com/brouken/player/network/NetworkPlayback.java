package com.brouken.player.network;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NetworkPlayback implements Closeable {
    private static final Pattern RANGE = Pattern.compile("bytes=(\\d*)-(\\d*)");
    private static final int MAX_HEADERS = 16384;
    private final Context context;
    private final String serverId;
    private final List<String> path;
    private final long length;
    private final String route = "/" + UUID.randomUUID();
    private final ServerSocket listener;
    private final Set<Socket> clients = new HashSet<>();
    private final ThreadPoolExecutor requests = new ThreadPoolExecutor(0, 4, 20, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> new Thread(task, "network-playback-read"));
    private boolean closed;

    public NetworkPlayback(final Context context, final Uri source) throws IOException {
        final List<String> parts = source.getPathSegments();
        if (!NetworkProvider.isRemote(source) || parts.size() < 2) {
            throw new IOException("Invalid network file");
        }
        this.context = context.getApplicationContext();
        serverId = parts.get(0);
        path = parts.subList(1, parts.size());
        length = NetworkProvider.size(source);
        listener = new ServerSocket(0, 4, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
        new Thread(this::accept, "network-playback-listener").start();
    }

    public Uri uri() {
        return Uri.parse("http://127.0.0.1:" + listener.getLocalPort() + route);
    }

    private void accept() {
        try {
            while (!listener.isClosed()) {
                final Socket client = listener.accept();
                synchronized (clients) {
                    if (closed) {
                        closeSocket(client);
                        return;
                    }
                    clients.add(client);
                    try {
                        requests.execute(() -> serve(client));
                    } catch (RejectedExecutionException e) {
                        clients.remove(client);
                        closeSocket(client);
                    }
                }
            }
        } catch (IOException e) {
            close();
        }
    }

    private void serve(final Socket client) {
        try {
            client.setSoTimeout(5000);
            final InputStream input = new BufferedInputStream(client.getInputStream());
            final OutputStream output = new BufferedOutputStream(client.getOutputStream());
            final String[] lines = readHeaders(input).split("\\r\\n");
            final String[] request = lines[0].split(" ", 3);
            if (request.length != 3 || !route.equals(request[1])) {
                empty(output, "404 Not Found", "");
                return;
            }
            final boolean head = "HEAD".equals(request[0]);
            if (!head && !"GET".equals(request[0])) {
                empty(output, "405 Method Not Allowed", "Allow: GET, HEAD\r\n");
                return;
            }
            String header = null;
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].regionMatches(true, 0, "Range:", 0, 6)) {
                    header = lines[i].substring(6).trim();
                    break;
                }
            }
            final boolean partial = length >= 0 && header != null;
            final long[] range = partial ? range(header, length) : new long[]{0, length - 1};
            if (range == null) {
                empty(output, "416 Range Not Satisfiable", "Content-Range: bytes */" + length + "\r\n");
                return;
            }
            final long count = length < 0 ? -1 : range[1] - range[0] + 1;
            final String headers = (length < 0 ? "" : "Accept-Ranges: bytes\r\nContent-Length: " + count + "\r\n")
                    + (partial ? "Content-Range: bytes " + range[0] + "-" + range[1] + "/" + length + "\r\n" : "");
            final String status = partial ? "206 Partial Content" : "200 OK";
            if (head || count == 0) {
                reply(output, status, headers);
                return;
            }
            stream(client, output, status, headers, range[0], count);
        } catch (IOException ignored) {
        } finally {
            closeSocket(client);
            synchronized (clients) {
                clients.remove(client);
            }
        }
    }

    private void stream(final Socket client, final OutputStream output, final String status,
                        final String headers, final long offset, final long count) throws IOException {
        boolean started = false;
        try {
            final Server server = Server.load(context, serverId);
            try (RemoteFiles files = new RemoteFiles(server, path);
                 InputStream upstream = files.open(offset)) {
                started = true;
                reply(output, status, headers);
                final byte[] buffer = new byte[64 * 1024];
                long left = count;
                while (!client.isClosed() && left != 0) {
                    final int read = upstream.read(buffer, 0, left < 0 ? buffer.length : (int) Math.min(left, buffer.length));
                    if (read < 0) break;
                    output.write(buffer, 0, read);
                    if (left > 0) left -= read;
                }
                output.flush();
            }
        } catch (Exception error) {
            if (!started) empty(output, "502 Bad Gateway", "");
        }
    }

    private static String readHeaders(final InputStream input) throws IOException {
        final StringBuilder result = new StringBuilder();
        int ending = 0;
        final String delimiter = "\r\n\r\n";
        while (result.length() < MAX_HEADERS) {
            final int value = input.read();
            if (value < 0) throw new EOFException();
            result.append((char) value);
            ending = value == delimiter.charAt(ending) ? ending + 1 : value == '\r' ? 1 : 0;
            if (ending == delimiter.length()) return result.toString();
        }
        throw new IOException("Request headers too large");
    }

    private static long[] range(final String value, final long length) {
        final Matcher match = RANGE.matcher(value);
        if (!match.matches() || length <= 0) return null;
        try {
            final String first = match.group(1);
            final String last = match.group(2);
            if (first.isEmpty()) {
                final long suffix = Long.parseLong(last);
                return suffix > 0 ? new long[]{Math.max(0, length - suffix), length - 1} : null;
            }
            final long start = Long.parseLong(first);
            final long end = last.isEmpty() ? length - 1 : Math.min(Long.parseLong(last), length - 1);
            return start <= end ? new long[]{start, end} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void empty(final OutputStream output, final String status, final String headers) throws IOException {
        reply(output, status, "Content-Length: 0\r\n" + headers);
    }

    private static void reply(final OutputStream output, final String status, final String headers) throws IOException {
        output.write(("HTTP/1.1 " + status + "\r\nConnection: close\r\n" + headers + "\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        output.flush();
    }

    private static void closeSocket(final Socket socket) {
        try { socket.close(); } catch (IOException ignored) {}
    }

    @Override
    public void close() {
        synchronized (clients) {
            if (closed) return;
            closed = true;
            try { listener.close(); } catch (IOException ignored) {}
            for (final Socket client : clients) closeSocket(client);
            requests.shutdownNow();
        }
    }
}
