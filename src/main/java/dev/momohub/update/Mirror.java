package dev.momohub.update;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.function.IntConsumer;

public enum Mirror {
    AUTO("自动选择"), FIRST("gh-proxy.com"), SECOND("ghfast.top");

    public final String label;
    Mirror(String name) { label = name; }

    public static Mirror of(int n) {
        return n >= 0 && n < values().length ? values()[n] : AUTO;
    }

    public byte[] fetch(String path, int limit, IntConsumer progress) throws IOException {
        IOException failure = null;
        for (Mirror m : this == AUTO ? List.of(FIRST, SECOND) : List.of(this)) {
            try {
                return m.request(path,limit,progress);
            } catch (IOException e) {
                failure = e;
            }
        }
        throw failure;
    }

    URI url(String path) { return URI.create("https://" + label + "/https://github.com/" + path); }

    private byte[] request(String path, int limit, IntConsumer progress) throws IOException {
        URI uri = url(path);
        long deadline = System.nanoTime() + 60_000_000_000L;
        for (int i=0; i<4; i++) {
            HttpURLConnection conn = (HttpURLConnection)uri.toURL().openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent","MomoHub-Fabric");
            conn.setUseCaches(false);
            try {
                int status = conn.getResponseCode();
                if (status >= 300 && status < 400 && conn.getHeaderField("Location") != null) {
                    URI next = uri.resolve(conn.getHeaderField("Location"));
                    if (!"https".equals(next.getScheme()) || !label.equalsIgnoreCase(next.getHost())
                        || next.getUserInfo() != null || next.getPort() != -1) throw new IOException("External redirect blocked");
                    uri = next;
                    continue;
                }
                if (status != 200 || conn.getContentLengthLong() > limit || String.valueOf(conn.getContentType()).startsWith("text/html"))
                    throw new IOException("Mirror response rejected (HTTP " + status + ")");
                try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count=in.read(buffer)) != -1) {
                        if (out.size()+count > limit || System.nanoTime()>deadline) throw new IOException("Limit exceeded");
                        out.write(buffer,0,count);
                        progress.accept(out.size());
                    }
                    return out.toByteArray();
                }
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
}
