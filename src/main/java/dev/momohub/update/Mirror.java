package dev.momohub.update;

import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

public enum Mirror {
    AUTO("自动选择", null), FIRST("gh-proxy.com"), SECOND("ghfast.top"),
    OFFICIAL("GitHub 官方", "github.com"), GH_PROXY_ORG("gh-proxy.org"),
    IMCIEL("ghproxy.imciel.com"), MONKEYRAY("ghproxy.monkeyray.net");

    private static final List<Mirror> DEFAULT_ORDER=List.of(FIRST,GH_PROXY_ORG,OFFICIAL,IMCIEL,MONKEYRAY,SECOND);
    private static final Set<String> GITHUB_HOSTS=Set.of("github.com","raw.githubusercontent.com",
        "release-assets.githubusercontent.com","objects.githubusercontent.com");
    public final String label;
    private final String host;

    Mirror(String host) { this(host,host); }
    Mirror(String label,String host) { this.label=label;this.host=host; }

    public String displayName() {
        return switch(this) {
            case AUTO -> dev.momohub.Texts.t("update.mirror_auto",label);
            case OFFICIAL -> dev.momohub.Texts.t("update.mirror_official",label);
            default -> label;
        };
    }

    public static Mirror of(int n) {
        return n>=0 && n<values().length ? values()[n] : AUTO;
    }

    List<Mirror> candidates() {
        if(this==AUTO) return DEFAULT_ORDER;
        var order=new ArrayList<>(DEFAULT_ORDER);
        order.remove(this);
        order.addFirst(this);
        return order;
    }

    public byte[] fetch(String path,int limit,IntConsumer progress) throws IOException {
        var failure=new IOException("All download sources failed");
        for(Mirror source : this==AUTO ? DEFAULT_ORDER : List.of(this)) {
            try {
                return source.request(path,limit,progress);
            } catch(IOException e) {
                failure.addSuppressed(new IOException(source.label+": "+e.getMessage(),e));
            }
        }
        throw failure;
    }

    URI url(String path) {
        if(this==AUTO || this==OFFICIAL) return URI.create("https://github.com/"+path);
        return URI.create("https://"+host+"/https://github.com/"+path);
    }

    boolean allowsRedirect(URI next) {
        String target=next.getHost();
        return "https".equalsIgnoreCase(next.getScheme()) && next.getUserInfo()==null &&
            (next.getPort()==-1 || next.getPort()==443) && target!=null &&
            (target.equalsIgnoreCase(host) || GITHUB_HOSTS.contains(target.toLowerCase(Locale.ROOT)));
    }

    private byte[] request(String path,int limit,IntConsumer progress) throws IOException {
        URI uri=url(path);
        boolean small=limit<=4096;
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(small?20:180);
        for(int i=0;i<6;i++) {
            if(System.nanoTime()>deadline) throw new SocketTimeoutException("Download timed out");
            var conn=(HttpURLConnection)uri.toURL().openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(small?8000:20000);
            conn.setRequestProperty("User-Agent","MomoHub-Fabric");
            conn.setRequestProperty("Accept-Encoding","identity");
            conn.setUseCaches(false);
            try {
                int status=conn.getResponseCode();
                String location=conn.getHeaderField("Location");
                if(status>=300 && status<400 && location!=null) {
                    URI next;
                    try {
                        next=uri.resolve(location);
                    } catch(IllegalArgumentException e) {
                        throw new IOException("Invalid redirect",e);
                    }
                    if(!allowsRedirect(next)) throw new IOException("External redirect blocked");
                    uri=next;
                    continue;
                }
                long expected=conn.getContentLengthLong();
                String contentType=String.valueOf(conn.getContentType()).toLowerCase(Locale.ROOT);
                if(status!=200 || expected>limit || contentType.startsWith("text/html"))
                    throw new IOException("Response rejected (HTTP "+status+")");
                try(InputStream in=conn.getInputStream();var out=new ByteArrayOutputStream()) {
                    byte[] buffer=new byte[16384];
                    for(int n;(n=in.read(buffer))!=-1;) {
                        if(System.nanoTime()>deadline) throw new SocketTimeoutException("Download timed out");
                        if(out.size()+n>limit) throw new IOException("File exceeds size limit");
                        out.write(buffer,0,n);
                        progress.accept(out.size());
                    }
                    if(out.size()==0 || (expected>=0 && out.size()!=expected))
                        throw new EOFException("Incomplete response");
                    return out.toByteArray();
                }
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
}
