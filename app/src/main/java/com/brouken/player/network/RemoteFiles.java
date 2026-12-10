package com.brouken.player.network;

import android.net.Uri;
import android.util.Base64;
import android.util.Xml;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.UserInfo;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.xmlpull.v1.XmlPullParser;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import jcifs.CIFSContext;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.NtlmPasswordAuthenticator;
import jcifs.smb.SmbFile;
import okhttp3.Credentials;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.HttpUrl;

final class RemoteFiles implements Closeable {
    static final class Entry {
        final String name;
        final boolean directory;
        final long size;

        Entry(String name, boolean directory, long size) {
            this.name = name;
            this.directory = directory;
            this.size = size;
        }
    }

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false).build();
    private final Server server;
    private final Uri uri;
    private FTPClient ftp;
    private Session ssh;
    private ChannelSftp sftp;
    private CIFSContext smb;
    private SmbFile share;
    private Response response;

    RemoteFiles(Server server, List<String> path) throws Exception {
        this.server = server;
        uri = server.child(path);
        String host = uri.getHost();
        int port = uri.getPort();
        try {
            switch (uri.getScheme()) {
                case "ftp":
                    ftp = new FTPClient();
                    ftp.setConnectTimeout(10000);
                    ftp.setDefaultTimeout(15000);
                    ftp.setDataTimeout(15000);
                    ftp.connect(host, port < 0 ? 21 : port);
                    if (!ftp.login(server.user.isEmpty() ? "anonymous" : server.user, server.password))
                        throw new IOException("FTP login failed");
                    ftp.enterLocalPassiveMode();
                    ftp.setFileType(FTP.BINARY_FILE_TYPE);
                    break;
                case "sftp":
                    JSch jsch = new JSch();
                    jsch.setHostKeyRepository(new PinnedKey(server.fingerprint));
                    ssh = jsch.getSession(server.user, host, port < 0 ? 22 : port);
                    ssh.setConfig("StrictHostKeyChecking", "yes");
                    if (android.os.Build.VERSION.SDK_INT < 30) {
                        ssh.setConfig("kex", "ecdh-sha2-nistp256,ecdh-sha2-nistp384,"
                                + "ecdh-sha2-nistp521,diffie-hellman-group14-sha256,"
                                + "diffie-hellman-group16-sha512");
                        // JSch probes its default KEX list even when none of it is offered.
                        ssh.setConfig("CheckKexes", "");
                    }
                    ssh.setPassword(server.password);
                    ssh.setTimeout(15000);
                    ssh.connect(10000);
                    sftp = (ChannelSftp) ssh.openChannel("sftp");
                    sftp.connect(10000);
                    break;
                case "smb":
                    Properties props = new Properties();
                    props.setProperty("jcifs.smb.client.minVersion", "SMB202");
                    props.setProperty("jcifs.smb.client.connTimeout", "10000");
                    props.setProperty("jcifs.smb.client.responseTimeout", "15000");
                    props.setProperty("jcifs.smb.client.soTimeout", "20000");
                    smb = new BaseContext(new PropertyConfiguration(props));
                    CIFSContext login = server.user.isEmpty() ? smb.withGuestCrendentials()
                            : smb.withCredentials(new NtlmPasswordAuthenticator(server.user, server.password));
                    share = new SmbFile(uri.toString(), login);
                    break;
                case "http":
                case "https":
                    break;
                default:
                    throw new IOException("Unsupported server type");
            }
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    List<Entry> list() throws Exception {
        List<Entry> entries = new ArrayList<>();
        if (ftp != null) {
            FTPFile[] files = ftp.listFiles(uri.getPath());
            if (ftp.getReplyCode() >= 400) throw new IOException("FTP listing failed");
            for (FTPFile file : files)
                entries.add(new Entry(file.getName(), file.isDirectory(), file.getSize()));
        } else if (sftp != null) {
            for (ChannelSftp.LsEntry file : sftp.ls(uri.getPath()))
                entries.add(new Entry(file.getFilename(), file.getAttrs().isDir(), file.getAttrs().getSize()));
        } else if (share != null) {
            try (SmbFile folder = new SmbFile(directory(), share.getContext())) {
                for (SmbFile file : folder.listFiles()) {
                    try (SmbFile child = file) {
                        boolean dir = child.isDirectory();
                        entries.add(new Entry(child.getName().replaceFirst("/$", ""), dir, dir ? 0 : child.length()));
                    }
                }
            }
        } else {
            listDav(entries);
        }
        entries.removeIf(e -> e.name.isEmpty() || e.name.equals(".") || e.name.equals("..")
                || e.name.contains("/") || e.name.contains("\\") || e.name.contains("\r") || e.name.contains("\n"));
        entries.sort((a, b) -> a.directory == b.directory
                ? a.name.compareToIgnoreCase(b.name) : a.directory ? -1 : 1);
        return entries;
    }

    private String directory() {
        String address = uri.toString();
        return address.endsWith("/") ? address : address + "/";
    }

    private Request.Builder request(String address) {
        Request.Builder request = new Request.Builder().url(address);
        if (!server.user.isEmpty())
            request.header("Authorization", Credentials.basic(server.user, server.password));
        return request;
    }

    private Response executeDav(Request request) throws IOException {
        for (int redirects = 0; redirects < 5; redirects++) {
            Response result = HTTP.newCall(request).execute();
            int status = result.code();
            if (status != 301 && status != 302 && status != 307 && status != 308) return result;
            String location = result.header("Location");
            HttpUrl from = request.url();
            HttpUrl to = location == null ? null : from.resolve(location);
            result.close();
            if (to == null || (from.isHttps() && !to.isHttps())
                    || !to.username().isEmpty() || !to.password().isEmpty()) {
                throw new IOException("WebDAV redirected to a different server");
            }
            Request.Builder redirect = request.newBuilder().url(to);
            if (!from.host().equals(to.host()) || from.port() != to.port()) {
                if (!request.method().equals("GET") || !to.isHttps()) {
                    throw new IOException("WebDAV redirected to a different server");
                }
                redirect.removeHeader("Authorization");
            }
            request = redirect.build();
        }
        throw new IOException("Too many WebDAV redirects");
    }

    private void listDav(List<Entry> entries) throws Exception {
        String body = "<propfind xmlns='DAV:'><prop><resourcetype/><getcontentlength/></prop></propfind>";
        Request request = request(directory()).header("Depth", "1").method("PROPFIND",
                RequestBody.create(okhttp3.MediaType.get("application/xml"), body)).build();
        try (Response listing = executeDav(request)) {
            if (!listing.isSuccessful()) throw new IOException("WebDAV HTTP " + listing.code());
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(listing.body().byteStream(), null);
            String href = null;
            boolean dir = false;
            long size = -1;
            for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                String tag = parser.getName();
                if (event == XmlPullParser.START_TAG) {
                    if ("response".equals(tag)) {
                        href = null;
                        dir = false;
                        size = -1;
                    } else if ("href".equals(tag)) href = parser.nextText();
                    else if ("collection".equals(tag)) dir = true;
                    else if ("getcontentlength".equals(tag)) {
                        try { size = Long.parseLong(parser.nextText()); } catch (NumberFormatException ignored) {}
                    }
                } else if (event == XmlPullParser.END_TAG && "response".equals(tag) && href != null) {
                    HttpUrl directory = listing.request().url();
                    HttpUrl child = directory.resolve(href);
                    if (child == null || !child.host().equals(directory.host())
                            || child.port() != directory.port() || !child.scheme().equals(directory.scheme()))
                        continue;
                    List<String> parts = Uri.parse(child.toString()).getPathSegments();
                    List<String> parent = Uri.parse(directory.toString()).getPathSegments();
                    if (parts.size() == parent.size() + 1 && parts.subList(0, parent.size()).equals(parent))
                        entries.add(new Entry(parts.get(parent.size()), dir, size));
                }
            }
        }
    }

    InputStream open(long offset) throws Exception {
        if (ftp != null) {
            ftp.setRestartOffset(offset);
            InputStream stream = ftp.retrieveFileStream(uri.getPath());
            if (stream == null) throw new IOException("FTP read failed");
            return stream;
        }
        if (sftp != null) return sftp.get(uri.getPath(), null, offset);
        if (share != null) {
            jcifs.smb.SmbFileInputStream stream = new jcifs.smb.SmbFileInputStream(share);
            if (stream.skip(offset) != offset) {
                stream.close();
                throw new IOException("SMB seek failed");
            }
            return stream;
        }
        if (response != null) response.close();
        Request.Builder req = request(uri.toString()).header("Accept-Encoding", "identity");
        if (offset > 0) req.header("Range", "bytes=" + offset + "-");
        response = executeDav(req.build());
        if (!response.isSuccessful() || (offset > 0 && (response.code() != 206
                || !response.header("Content-Range", "").startsWith("bytes " + offset + "-"))))
            throw new IOException("WebDAV read failed (HTTP " + response.code() + ")");
        return response.body().byteStream();
    }

    boolean canReopen() {
        return ftp == null;
    }

    long length() throws IOException {
        if (share != null) return share.length();
        if (ftp != null || sftp != null) return -1;
        try (Response probe = executeDav(request(uri.toString())
                .header("Accept-Encoding", "identity").header("Range", "bytes=0-0").build())) {
            if (probe.code() == 206) {
                String range = probe.header("Content-Range", "");
                if (range.startsWith("bytes 0-0/")) {
                    try {
                        return Long.parseLong(range.substring("bytes 0-0/".length()));
                    } catch (NumberFormatException ignored) {}
                }
                throw new IOException("Invalid WebDAV byte range");
            }
            if (probe.code() == 200) throw new IOException("This WebDAV server does not support byte ranges for this file");
            throw new IOException("WebDAV HTTP " + probe.code());
        }
    }

    @Override public void close() {
        if (response != null) response.close();
        if (sftp != null) sftp.disconnect();
        if (ssh != null) ssh.disconnect();
        if (share != null) share.close();
        try { if (smb != null) smb.close(); } catch (Exception ignored) {}
        try { if (ftp != null && ftp.isConnected()) ftp.disconnect(); } catch (IOException ignored) {}
    }

    private static final class PinnedKey implements HostKeyRepository {
        private final String expected;
        PinnedKey(String expected) { this.expected = expected; }
        public int check(String host, byte[] key) {
            try {
                String actual = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(key),
                        Base64.NO_WRAP | Base64.NO_PADDING);
                return ("SHA256:" + actual).equals(expected) ? OK : CHANGED;
            } catch (Exception e) { return CHANGED; }
        }
        public void add(HostKey key, UserInfo user) {}
        public void remove(String host, String type) {}
        public void remove(String host, String type, byte[] key) {}
        public String getKnownHostsRepositoryID() { return "Server fingerprint"; }
        public HostKey[] getHostKey() { return new HostKey[0]; }
        public HostKey[] getHostKey(String host, String type) { return getHostKey(); }
    }
}
