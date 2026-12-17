package com.brouken.player.network;

import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.IOException;
import java.io.StringReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

final class Dlna {
    private static final String CONTENT_DIRECTORY = "urn:schemas-upnp-org:service:ContentDirectory:";
    private static final String DISCOVERY = "M-SEARCH * HTTP/1.1\r\n"
            + "HOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n"
            + "ST: urn:schemas-upnp-org:device:MediaServer:1\r\n\r\n";
    private static final MediaType XML = MediaType.get("text/xml; charset=utf-8");
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followRedirects(false).connectTimeout(4, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS).build();
    private static final long XML_LIMIT = 2 * 1024 * 1024;
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 30;

    private Dlna() {}

    static final class Server {
        final String name;
        final HttpUrl control;
        final String service;

        Server(String name, HttpUrl control, String service) {
            this.name = name;
            this.control = control;
            this.service = service;
        }
    }

    static final class Item {
        final String id;
        final String name;
        final boolean folder;
        final HttpUrl stream;

        Item(String id, String name, boolean folder, HttpUrl stream) {
            this.id = id;
            this.name = name;
            this.folder = folder;
            this.stream = stream;
        }
    }

    static final class Listing {
        final List<Item> items = new ArrayList<>();
        boolean partial;
    }

    static List<Server> discover() throws Exception {
        Map<HttpUrl, InetAddress> locations = new LinkedHashMap<>();
        byte[] request = DISCOVERY.getBytes(StandardCharsets.US_ASCII);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(300);
            InetAddress multicast = InetAddress.getByName("239.255.255.250");
            DatagramPacket packet = new DatagramPacket(request, request.length, multicast, 1900);
            socket.send(packet);
            long deadline = SystemClock.elapsedRealtime() + 3_000L;
            byte[] bytes = new byte[4096];
            while (!Thread.currentThread().isInterrupted() && SystemClock.elapsedRealtime() < deadline
                    && locations.size() < 16) {
                DatagramPacket reply = new DatagramPacket(bytes, bytes.length);
                try {
                    socket.receive(reply);
                    String headers = new String(bytes, 0, reply.getLength(), StandardCharsets.US_ASCII);
                    for (String line : headers.split("\\r?\\n")) {
                        if (!line.regionMatches(true, 0, "location:", 0, 9)) continue;
                        HttpUrl location = url(line.substring(9).trim());
                        if (location != null) locations.putIfAbsent(location, reply.getAddress());
                    }
                } catch (SocketTimeoutException ignored) {
                }
            }
        }
        List<Server> servers = new ArrayList<>();
        Map<HttpUrl, Server> controls = new LinkedHashMap<>();
        for (Map.Entry<HttpUrl, InetAddress> entry : locations.entrySet()) {
            if (Thread.currentThread().isInterrupted()) break;
            HttpUrl location = entry.getKey();
            try {
                // Accept descriptions only from the device that answered the discovery request.
                if (!entry.getValue().equals(InetAddress.getByName(location.host()))) continue;
                Server server = describe(location);
                if (server != null && controls.putIfAbsent(server.control, server) == null) servers.add(server);
            } catch (Exception unavailable) {
            }
        }
        return servers;
    }

    static Server describe(HttpUrl location) throws Exception {
        XmlPullParser xml = parser(request(new Request.Builder().url(location).build()));
        String name = location.host();
        String service = null;
        String control = null;
        String urlBase = null;
        boolean inService = false;
        for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
            if (event == XmlPullParser.START_TAG) {
                switch (xml.getName()) {
                    case "friendlyName": name = xml.nextText(); break;
                    case "URLBase": urlBase = xml.nextText(); break;
                    case "service": inService = true; service = null; control = null; break;
                    case "serviceType": if (inService) service = xml.nextText(); break;
                    case "controlURL": if (inService) control = xml.nextText(); break;
                    default: break;
                }
            } else if (event == XmlPullParser.END_TAG && xml.getName().equals("service")) {
                inService = false;
                if (service == null || !service.matches(CONTENT_DIRECTORY + "[0-9]+") || control == null) continue;
                HttpUrl base = urlBase == null ? location : url(urlBase.trim());
                if (base == null) base = location;
                HttpUrl endpoint = base.resolve(control.trim());
                if (endpoint != null && endpoint.host().equals(location.host())
                        && endpoint.username().isEmpty() && endpoint.password().isEmpty()) {
                    return new Server(name.trim().isEmpty() ? location.host() : name.trim(), endpoint, service);
                }
            }
        }
        return null;
    }

    static Listing browse(Server server, String id) throws Exception {
        Listing listing = new Listing();
        for (int offset = 0, page = 0; page < MAX_PAGES; page++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            String body = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                    + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                    + "<s:Body><u:Browse xmlns:u=\"" + server.service + "\">"
                    + "<ObjectID>" + TextUtils.htmlEncode(id) + "</ObjectID>"
                    + "<BrowseFlag>BrowseDirectChildren</BrowseFlag><Filter>*</Filter>"
                    + "<StartingIndex>" + offset + "</StartingIndex><RequestedCount>"
                    + PAGE_SIZE + "</RequestedCount><SortCriteria/>"
                    + "</u:Browse></s:Body></s:Envelope>";
            Request query = new Request.Builder().url(server.control)
                    .header("SOAPACTION", "\"" + server.service + "#Browse\"")
                    .post(RequestBody.create(body, XML)).build();
            XmlPullParser xml = parser(request(query));
            String result = null;
            int returned = 0;
            int total = 0;
            for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
                if (event != XmlPullParser.START_TAG) continue;
                switch (xml.getName()) {
                    case "Result": result = xml.nextText(); break;
                    case "NumberReturned": returned = Integer.parseInt(xml.nextText().trim()); break;
                    case "TotalMatches": total = Integer.parseInt(xml.nextText().trim()); break;
                    default: break;
                }
            }
            if (result == null) throw new IOException("Missing DLNA content directory");
            if (!result.trim().isEmpty()) readItems(server, result, listing.items);
            if (returned <= 0) return listing;
            offset += returned;
            if (total > 0 ? offset >= total : returned < PAGE_SIZE) return listing;
        }
        listing.partial = true;
        return listing;
    }

    private static void readItems(Server server, String result, List<Item> into) throws Exception {
        XmlPullParser xml = parser(result);
        for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
            if (event != XmlPullParser.START_TAG) continue;
            boolean folder = xml.getName().equals("container");
            if (!folder && !xml.getName().equals("item")) continue;
            int level = xml.getDepth();
            String id = xml.getAttributeValue(null, "id");
            String title = null;
            HttpUrl resource = null;
            boolean original = false;
            while ((event = xml.next()) != XmlPullParser.END_DOCUMENT
                    && (event != XmlPullParser.END_TAG || xml.getDepth() > level)) {
                if (event != XmlPullParser.START_TAG || xml.getDepth() != level + 1) continue;
                if (xml.getName().equals("title")) {
                    title = xml.nextText();
                } else if (xml.getName().equals("res")) {
                    String protocol = xml.getAttributeValue(null, "protocolInfo");
                    HttpUrl candidate = server.control.resolve(xml.nextText().trim());
                    if (protocol == null || candidate == null || !candidate.username().isEmpty()
                            || !candidate.password().isEmpty()) continue;
                    String[] fields = protocol.split(":", 4);
                    if (fields.length < 4 || !fields[0].equalsIgnoreCase("http-get")
                            || !(fields[2].startsWith("video/") || fields[2].startsWith("audio/"))) continue;
                    boolean direct = !fields[3].contains("DLNA.ORG_CI=1");
                    if (resource == null || direct && !original) {
                        resource = candidate;
                        original = direct;
                    }
                }
            }
            if (id != null && title != null && !title.trim().isEmpty() && (folder || resource != null)) {
                into.add(new Item(id, title.trim(), folder, resource));
            }
        }
    }

    private static XmlPullParser parser(String text) throws Exception {
        XmlPullParser parser = Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        parser.setInput(new StringReader(text));
        return parser;
    }

    private static HttpUrl url(String value) {
        HttpUrl url = HttpUrl.parse(value);
        return url != null && url.username().isEmpty() && url.password().isEmpty() ? url : null;
    }

    private static String request(Request request) throws IOException {
        try (Response response = HTTP.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("DLNA returned HTTP " + response.code());
            }
            okio.BufferedSource source = response.body().source();
            if (source.request(XML_LIMIT + 1)) throw new IOException("DLNA response is too large");
            return source.readUtf8();
        }
    }
}
