package dev.momohub.update;

import dev.momohub.BuildInfo;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.function.IntConsumer;
import java.util.jar.JarInputStream;
import com.google.gson.JsonParser;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.momohub.update.Updates.Phase.*;

public final class Updates {
    public enum Phase { IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, STAGED, FAILED }
    public record State(Phase phase, String message, String action, int progress) {
        public boolean locked() { return phase == CHECKING || phase == DOWNLOADING || phase == STAGED; }
    }
    @FunctionalInterface interface Fetch {
        byte[] get(Mirror mirror, String path, int max, IntConsumer progress) throws IOException;
    }
    @FunctionalInterface interface Stage {
        void save(byte[] jar, String sha) throws IOException;
    }

    private final BuildInfo build;
    private final Fetch fetch;
    private final Stage stage;
    private final byte[] key;
    private volatile State state = new State(IDLE,"尚未检查更新","检查更新",0);
    private Release available;
    private volatile boolean auto;

    public Updates(Path installed, Path mods) {
        this(BuildInfo.CURRENT,Mirror::fetch,(jar,sha) -> Installer.schedule(installed,mods,jar,sha),readKey());
    }

    Updates(BuildInfo build, Fetch fetch, Stage stage, byte[] key) {
        this.build=build;
        this.fetch=fetch;
        this.stage=stage;
        this.key=key;
    }

    private static byte[] readKey() {
        try (var in = Updates.class.getResourceAsStream("/momohub.pub")) {
            return in == null ? new byte[0] : in.readAllBytes();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    public State state() { return state; }
    public void automatic(boolean on, Mirror mirror) {
        auto = on;
        if (on) start(mirror,true);
    }

    public synchronized void start(Mirror mirror, boolean startup) {
        if (state.locked()) return;
        Release selected = state.phase() == AVAILABLE ? available : null;
        state = new State(CHECKING,"正在连接 GitHub 代理","检查中…",0);
        Thread.ofVirtual().name("MomoHub update").start(() -> run(mirror,selected,startup));
    }

    private void run(Mirror mirror, Release selected, boolean startup) {
        try {
            String releases = build.repository() + "/releases/";
            Release release = selected;
            if (release == null) {
                byte[] manifest = fetch.get(mirror,releases+"latest/download/momohub-"+build.minecraft()+".txt",4096,n -> {});
                release = Release.verify(manifest,build,key);
                if (!release.newerThan(build.version())) {
                    state = new State(CURRENT,"已是最新版本","重新检查",0);
                    return;
                }
                available = release;
                if (!auto) {
                    state = new State(AVAILABLE,"发现新版本  v"+release.version(),"下载更新",0);
                    return;
                }
            }
            if (startup && !auto) {
                state = new State(AVAILABLE,"发现新版本  v"+release.version(),"下载更新",0);
                return;
            }
            String version = release.version();
            String name = "momohub-"+version+"-mc"+build.minecraft()+".jar";
            int total = release.bytes();
            state = new State(DOWNLOADING,"正在下载  v"+version,"0%",0);
            byte[] jar = fetch.get(mirror,releases+"download/v"+version+"/"+name,total,n -> {
                int percent = Math.min(99, (int)(n*100L/total));
                state = new State(DOWNLOADING,"正在下载  v"+version,percent+"%",percent);
            });
            release.validate(jar);
            verifyMod(jar,version);
            if (startup && !auto) {
                state = new State(AVAILABLE,"发现新版本  v"+version,"下载更新",0);
                return;
            }
            state = new State(DOWNLOADING,"正在准备安装","校验完成",100);
            stage.save(jar,release.sha256());
            state = new State(STAGED,"v"+version+" 将在游戏退出后安装","重启生效",100);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            fail("更新校验失败，已拦截",e);
        } catch (Exception e) {
            fail(state.progress()==100 ? "无法安排安装，请检查 mods 目录" : "未获取到发布文件，稍后重试",e);
        }
    }

    private void fail(String message, Exception e) {
        System.getLogger("MomoHub").log(System.Logger.Level.WARNING,message+": "+e.getMessage());
        state = new State(FAILED,message,"重试",0);
    }

    private void verifyMod(byte[] jar,String version) throws IOException, GeneralSecurityException {
        try (JarInputStream zip = new JarInputStream(new ByteArrayInputStream(jar))) {
            for (var entry=zip.getNextJarEntry();entry!=null;entry=zip.getNextJarEntry()) {
                if (!entry.getName().equals("fabric.mod.json")) continue;
                var json=JsonParser.parseString(new String(zip.readNBytes(65536),UTF_8)).getAsJsonObject();
                if (json.get("id").getAsString().equals("momohub") && json.get("version").getAsString().equals(version)
                    && (json.has("custom") && json.getAsJsonObject("custom").has("momohub:target")
                        ? json.getAsJsonObject("custom").get("momohub:target").getAsString()
                        : json.getAsJsonObject("depends").get("minecraft").getAsString()).equals(build.minecraft())) return;
                break;
            }
        }
        throw new SignatureException("Mismatched mod metadata");
    }
}
