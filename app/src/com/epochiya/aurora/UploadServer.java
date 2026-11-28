package com.epochiya.aurora;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;

/**
 * A tiny web page on the home network for sending a background from a phone. It runs only while the "From your
 * phone" screen is open, accepts one picture at a time, needs the 4-digit code shown on the TV, locks after five
 * wrong codes and refuses anything over 25 MB. Only decoded pixels are kept (see Wallpaper.importImage).
 */
final class UploadServer {
    interface Listener {
        void onStatus(String text);

        void onReceived(String wallpaperName);

        void onLocked();
    }

    private static final int FIRST_PORT = 8640;
    private static final int MAX_BODY = 26 * 1024 * 1024;
    private static final int MAX_TRIES = 5;

    final String code;
    final String address;
    private final Context context;
    private final Listener listener;
    private ServerSocket server;
    private Thread thread;
    private volatile boolean running;
    private int wrong;

    UploadServer(Context c, Listener l) throws IOException {
        context = c.getApplicationContext();
        listener = l;
        SecureRandom rnd = new SecureRandom();
        code = String.format(Locale.ROOT, "%04d", rnd.nextInt(10000));
        InetAddress ip = lanAddress();
        if (ip == null) throw new IOException("This TV isn't connected to a home network.");
        IOException last = null;
        for (int port = FIRST_PORT; port < FIRST_PORT + 10 && server == null; port++) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(ip, port), 4);
                server = s;
            } catch (IOException e) {
                last = e;
            }
        }
        if (server == null) throw last != null ? last : new IOException("No free port.");
        address = "http://" + ip.getHostAddress() + ":" + server.getLocalPort();
    }

    void start() {
        running = true;
        thread = new Thread(this::loop, "aurora-upload");
        thread.start();
    }

    void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
        }
    }

    private void loop() {
        while (running) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(20000);
                handle(s);
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private void handle(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        OutputStream out = s.getOutputStream();
        String head = readHead(in);
        if (head == null) return;
        String[] lines = head.split("\r\n");
        String[] req = lines[0].split(" ");
        if (req.length < 2) return;
        String method = req[0], path = req[1];
        long length = 0;
        String type = "";
        for (String l : lines) {
            String low = l.toLowerCase(Locale.ROOT);
            if (low.startsWith("content-length:")) length = Long.parseLong(l.substring(15).trim());
            if (low.startsWith("content-type:")) type = l.substring(13).trim();
        }
        if ("GET".equals(method) && (path.equals("/") || path.startsWith("/?"))) {
            send(out, 200, page(null));
            return;
        }
        if (!"POST".equals(method) || !path.equals("/upload")) {
            send(out, 404, page("Nothing here. Open the address shown on the TV."));
            return;
        }
        if (length <= 0 || length > MAX_BODY) {
            send(out, 413, page("That picture is too large. The limit is 25 MB."));
            return;
        }
        listener.onStatus("Receiving a picture");
        byte[] body = readBody(in, (int) length);
        String boundary = null;
        for (String part : type.split(";")) {
            part = part.trim();
            if (part.startsWith("boundary=")) boundary = part.substring(9).replace("\"", "");
        }
        if (boundary == null) {
            send(out, 400, page("Something went wrong. Please try again."));
            return;
        }
        String sentCode = null;
        byte[] photo = null;
        byte[] marker = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        int pos = indexOf(body, marker, 0);
        while (pos >= 0) {
            int start = pos + marker.length + 2;
            int next = indexOf(body, marker, start);
            if (next < 0 || start >= body.length) break;
            int headEnd = indexOf(body, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), start);
            if (headEnd < 0 || headEnd > next) break;
            String partHead = new String(body, start, headEnd - start, StandardCharsets.ISO_8859_1);
            int dataStart = headEnd + 4, dataEnd = Math.max(dataStart, next - 2);
            if (partHead.contains("name=\"code\"")) {
                sentCode = new String(body, dataStart, dataEnd - dataStart, StandardCharsets.UTF_8).trim();
            } else if (partHead.contains("name=\"photo\"")) {
                photo = new byte[dataEnd - dataStart];
                System.arraycopy(body, dataStart, photo, 0, photo.length);
            }
            pos = next;
        }
        if (sentCode == null || !MessageDigest.isEqual(sentCode.getBytes(StandardCharsets.UTF_8), code.getBytes(StandardCharsets.UTF_8))) {
            wrong++;
            if (wrong >= MAX_TRIES) {
                send(out, 403, page("Too many wrong codes. Open the screen on the TV again to get a new one."));
                listener.onLocked();
                stop();
            } else {
                send(out, 403, page("That code doesn't match the one on the TV. Please try again."));
                listener.onStatus("A wrong code was entered");
            }
            return;
        }
        if (photo == null || photo.length == 0) {
            send(out, 400, page("Please choose a picture first."));
            return;
        }
        try {
            String name = Wallpaper.importImage(context, new ByteArrayInputStream(photo));
            send(out, 200, page("Done! Your picture is now the background on the TV."));
            listener.onReceived(name);
        } catch (IOException e) {
            send(out, 415, page(e.getMessage() != null ? e.getMessage() : "That file isn't a picture."));
            listener.onStatus("That file wasn't a picture");
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int state = 0, b;
        while ((b = in.read()) >= 0) {
            buf.write(b);
            if (buf.size() > 16 * 1024) return null;
            state = (b == '\r' && (state == 0 || state == 2)) || (b == '\n' && (state == 1 || state == 3)) ? state + 1 : 0;
            if (state == 4) return buf.toString("ISO-8859-1");
        }
        return null;
    }

    private static byte[] readBody(InputStream in, int length) throws IOException {
        byte[] body = new byte[length];
        int off = 0, n;
        while (off < length && (n = in.read(body, off, length - off)) > 0) off += n;
        if (off < length) throw new IOException("Upload interrupted");
        return body;
    }

    private static int indexOf(byte[] hay, byte[] needle, int from) {
        outer:
        for (int i = Math.max(0, from); i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static void send(OutputStream out, int status, String html) throws IOException {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + status + " OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n"
                + "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    /** The phone page: plain HTML, dark, one form. No scripts, no outside resources. */
    private static String page(String message) {
        String msg = message == null ? "" : "<p class=m>" + escape(message) + "</p>";
        return "<!doctype html><html lang=en><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'><title>Aurora background</title>"
                + "<style>:root{--bg:#0d1117;--panel:#161b22;--line:#30363d;--fg:#e6edf3;--muted:#8b949e;--accent:#1f6feb}"
                + "html,body{overflow-x:clip}body{margin:0;background:var(--bg);color:var(--fg);font:17px/1.5 system-ui,sans-serif}"
                + "main{max-width:30rem;margin:0 auto;padding:2.5rem 1.25rem}h1{font-size:1.6rem;margin:0 0 .5rem}"
                + "p{color:var(--muted);margin:.25rem 0 1.5rem}.m{color:var(--fg);background:var(--panel);border:1px solid var(--line);"
                + "border-radius:12px;padding:.9rem 1rem}label{display:block;margin:1.25rem 0 .4rem;color:var(--fg)}"
                + "input{width:100%;box-sizing:border-box;font:inherit;color:var(--fg);background:var(--panel);"
                + "border:1px solid var(--line);border-radius:12px;padding:.8rem}"
                + "input:focus-visible,button:focus-visible{outline:3px solid var(--accent);outline-offset:2px}"
                + "button{margin-top:1.75rem;width:100%;font:inherit;font-weight:600;color:#fff;background:var(--accent);"
                + "border:0;border-radius:999px;padding:.95rem}</style></head><body><main>"
                + "<h1>Send a background to your TV</h1><p>Pick a photo and type the code shown on the TV.</p>" + msg
                + "<form method=post action=/upload enctype=multipart/form-data>"
                + "<label for=photo>Photo</label><input id=photo name=photo type=file accept='image/*' required>"
                + "<label for=code>Code on the TV</label><input id=code name=code inputmode=numeric autocomplete=off "
                + "maxlength=4 pattern='[0-9]{4}' required>"
                + "<button type=submit>Send to TV</button></form></main></body></html>";
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"", "&quot;");
    }

    /** This TV's address on the home network (Wi-Fi or Ethernet). */
    static InetAddress lanAddress() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                String name = ni.getName();
                if (name.startsWith("tun") || name.startsWith("ppp")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
