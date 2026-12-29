package dev.momohub.update;

import static dev.momohub.Texts.t;

import dev.momohub.BuildInfo;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.jar.JarInputStream;
import com.google.gson.JsonParser;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.momohub.update.Updates.Phase.*;

public final class Updates {
    public enum Phase { IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, STAGED, FAILED }
    public record State(Phase phase, Supplier<String> status, Supplier<String> button, int progress) {
        public String message() { return status.get(); }
        public String action() { return button.get(); }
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
    private volatile State state = new State(IDLE,()->t("ui.updates_not_checked","尚未检查更新"),()->t("ui.check_updates","检查更新"),0);
    private Release available;
    private static final System.Logger LOG=System.getLogger("MomoHub");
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
        Release selected = state.phase() == AVAILABLE || state.phase() == FAILED ? available : null;
        state = new State(CHECKING,()->t("ui.checking_for_updates","正在检查更新"),()->t("ui.checking","检查中…"),0);
        Thread.ofVirtual().name("MomoHub update").start(() -> run(mirror,selected,startup));
    }

    private void run(Mirror mirror, Release selected, boolean startup) {
        String releases=build.repository()+"/releases/";
        List<Mirror> sources=mirror.candidates();
        try {
            Release release = selected;
            if (release == null) {
                release=check(sources,releases+"latest/download/momohub-"+build.minecraft()+".txt");
                if (release==null) {
                    state = new State(CURRENT,()->t("ui.up_to_date","已是最新版本"),()->t("ui.check_again","重新检查"),0);
                    return;
                }
                available = release;
                if (!auto) {
                    state = available(release.version());
                    return;
                }
            }
            if (startup && !auto) {
                state = available(release.version());
                return;
            }
            String version = release.version();
            String name = "momohub-"+version+"-mc"+build.minecraft()+".jar";
            byte[] jar=download(sources,releases+"download/v"+version+"/"+name,release);
            if (startup && !auto) {
                state = available(version);
                return;
            }
            state = new State(DOWNLOADING,()->t("ui.preparing_installation","正在准备安装"),()->t("ui.verified","校验完成"),100);
            stage.save(jar,release.sha256());
            state = new State(STAGED,()->t("update.will_install","v%s 将在游戏退出后安装",version),()->t("ui.restart_to_apply","重启生效"),100);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            fail(()->t("ui.update_verification_failed","更新校验失败，已拦截"),e);
        } catch (Exception e) {
            Supplier<String> message=switch(state.phase()) {
                case CHECKING -> ()->t("ui.could_not_check_for_updates_check_your_connection","无法获取更新清单，请检查网络");
                case DOWNLOADING -> state.progress()==100 ? ()->t("ui.could_not_prepare_installation_check_the_mods_folder","无法安排安装，请检查 mods 目录") : ()->t("ui.download_failed_on_all_sources_try_again","各线路下载均失败，可重试");
                default -> ()->t("ui.update_failed_try_again","更新失败，可重试");
            };
            fail(message,e);
        }
    }

    private static State available(String version) {
        return new State(AVAILABLE,()->t("update.available","发现新版本  v%s",version),()->t("ui.download_update","下载更新"),0);
    }

    private Release check(List<Mirror> sources,String path) throws IOException,GeneralSecurityException {
        boolean checked=false;
        GeneralSecurityException invalid=null;
        for(Mirror source:sources) {
            state=new State(CHECKING,()->t("update.check_source","正在检查 · %s",source.displayName()),()->t("ui.checking","检查中…"),0);
            try {
                Release release=Release.verify(fetch.get(source,path,4096,n->{}),build,key);
                if(release.newerThan(build.version())) return release;
                checked=true;
            } catch(GeneralSecurityException | IllegalArgumentException e) {
                invalid=new SignatureException("Invalid update manifest",e);
                logSource(source,e);
            } catch(IOException e) {
                logSource(source,e);
            }
        }
        if(checked) return null;
        if(invalid!=null) throw invalid;
        throw new IOException("No source provided a release manifest");
    }

    private byte[] download(List<Mirror> sources,String path,Release release) throws IOException,GeneralSecurityException {
        GeneralSecurityException invalid=null;
        int size=release.bytes();
        for(Mirror source:sources) {
            Supplier<String> message=()->t("update.download_source","下载 v%s · %s",release.version(),source.displayName());
            state=new State(DOWNLOADING,message,()->"0%",0);
            try {
                byte[] jar=fetch.get(source,path,size,n->{
                    int percent=Math.min(99,(int)(n*100L/size));
                    state=new State(DOWNLOADING,message,()->percent+"%",percent);
                });
                if(jar.length!=size) throw new EOFException("Incomplete release file ("+jar.length+"/"+size+")");
                release.validate(jar);
                verifyMod(jar,release.version());
                return jar;
            } catch(GeneralSecurityException | IllegalArgumentException e) {
                invalid=new SignatureException("Invalid release file",e);
                logSource(source,e);
            } catch(IOException e) {
                logSource(source,e);
            }
        }
        if(invalid!=null) throw invalid;
        throw new IOException("No source completed the download");
    }

    private static void logSource(Mirror source,Exception e) {
        LOG.log(System.Logger.Level.WARNING,"Update source "+source.label+": "+e.getMessage());
    }

    private void fail(Supplier<String> message, Exception e) {
        LOG.log(System.Logger.Level.WARNING,message.get()+": "+e.getMessage());
        state = new State(FAILED,message,()->t("ui.retry","重试"),0);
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
