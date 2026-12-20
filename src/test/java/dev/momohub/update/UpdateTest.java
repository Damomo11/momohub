package dev.momohub.update;

import dev.momohub.BuildInfo;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static dev.momohub.update.Updates.Phase.*;

class UpdateTest {
    private final BuildInfo build=new BuildInfo("0.1.0","1.21.11-26.3","Damomo11/momohub");
    private final KeyPair pair;
    private final byte[] jar;
    private final List<String> requests=new ArrayList<>();
    private final AtomicReference<byte[]> staged=new AtomicReference<>();

    UpdateTest() throws Exception {
        pair=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (JarOutputStream out=new JarOutputStream(bytes)) {
            out.putNextEntry(new JarEntry("fabric.mod.json"));
            out.write("""
                {"id":"momohub","version":"0.10.0","custom":{"momohub:target":"1.21.11-26.3"},"depends":{"minecraft":["1.21.11",">=26.1 <26.4-"]}}
                """.getBytes(UTF_8));
            out.closeEntry();
        }
        jar=bytes.toByteArray();
    }

    private byte[] sign(String mc,String version) throws Exception {
        String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jar));
        String payload=String.join("\n",build.repository(),mc,version,hash,""+jar.length);
        Signature sig=Signature.getInstance("Ed25519");
        sig.initSign(pair.getPrivate());
        sig.update(payload.getBytes(UTF_8));
        return (payload+"\n"+Base64.getEncoder().encodeToString(sig.sign())+"\n").getBytes(UTF_8);
    }

    private Updates service(byte[] manifest,byte[] download) {
        return new Updates(build,(mirror,path,max,progress)->{
            requests.add(mirror.url(path).toString());
            if(path.endsWith(".txt")) return manifest;
            progress.accept(download.length);
            return download;
        },(file,sha)->staged.set(file),pair.getPublic().getEncoded());
    }

    private void await(Updates updates,Updates.Phase expected) throws Exception {
        for (int i=0;i<200 && updates.state().phase()!=expected;i++) Thread.sleep(10);
        assertEquals(expected,updates.state().phase());
    }

    @Test void manualCheckNeedsSecondClickAndUsesProxyForBothFiles() throws Exception {
        var updates=service(sign("1.21.11-26.3","0.10.0"),jar);
        updates.start(Mirror.FIRST,false);
        await(updates,AVAILABLE);
        assertNull(staged.get());
        updates.start(Mirror.FIRST,false);
        await(updates,STAGED);
        assertArrayEquals(jar,staged.get());
        assertEquals(List.of(
            "https://gh-proxy.com/https://github.com/Damomo11/momohub/releases/latest/download/momohub-1.21.11-26.3.txt",
            "https://gh-proxy.com/https://github.com/Damomo11/momohub/releases/download/v0.10.0/momohub-0.10.0-mc1.21.11-26.3.jar"
        ),requests);
    }

    @Test void automaticDownloadsAndNoDowngrade() throws Exception {
        var updates=service(sign("1.21.11-26.3","0.10.0"),jar);
        updates.automatic(true,Mirror.SECOND);
        await(updates,STAGED);
        assertEquals(2,requests.size());
        assertTrue(requests.stream().allMatch(s->s.startsWith("https://ghfast.top/https://github.com/")));
        staged.set(null);
        updates=service(sign("1.21.11-26.3","0.0.9"),jar);
        updates.automatic(true,Mirror.SECOND);
        await(updates,CURRENT);
        assertNull(staged.get());
        assertTrue(new Release("1.10.0","",1).newerThan("1.9.9"));
    }

    @Test void rejectsTamperingWrongMinecraftAndUnrelatedMetadata() throws Exception {
        byte[] bad=sign("1.21.11-26.3","0.10.0");
        bad[0]^=1;
        for(Updates u:List.of(service(bad,jar),service(sign("26.2","0.10.0"),jar),
                service(sign("1.21.11-26.3","0.10.0"),new byte[jar.length]),service(sign("1.21.11-26.3","0.11.0"),jar))) {
            u.automatic(true,Mirror.FIRST);
            await(u,FAILED);
            assertNull(staged.get());
        }
    }

    @Test void offlineCanRetryWithoutInstalling() throws Exception {
        var u=new Updates(build,(m,p,max,progress)->{throw new IOException("offline");},
            (file,sha)->staged.set(file),pair.getPublic().getEncoded());
        for(int i=0;i<2;i++) {
            u.start(Mirror.AUTO,false);
            await(u,FAILED);
            assertFalse(u.state().locked());
            assertNull(staged.get());
        }
    }

    @Test void switchesSourcesAfterInterruptedTruncatedAndCorruptedDownloads() throws Exception {
        byte[] manifest=sign(build.minecraft(),"0.10.0");
        var attempts=new ArrayList<Mirror>();
        var u=new Updates(build,(mirror,path,max,progress)->{
            if(path.endsWith(".txt")) return manifest;
            attempts.add(mirror);
            progress.accept(jar.length/2);
            return switch(mirror) {
                case SECOND -> throw new IOException("Connection reset");
                case FIRST -> Arrays.copyOf(jar,jar.length/2);
                case GH_PROXY_ORG -> new byte[jar.length];
                case OFFICIAL -> jar;
                default -> throw new AssertionError("Unexpected fallback");
            };
        },(file,sha)->staged.set(file),pair.getPublic().getEncoded());
        u.automatic(true,Mirror.SECOND);
        await(u,STAGED);
        assertEquals(List.of(Mirror.SECOND,Mirror.FIRST,Mirror.GH_PROXY_ORG,Mirror.OFFICIAL),attempts);
        assertArrayEquals(jar,staged.get());
    }

    @Test void verifiesOtherSourcesWhenFirstManifestIsStale() throws Exception {
        byte[] stale=sign(build.minecraft(),"0.1.0");
        byte[] current=sign(build.minecraft(),"0.10.0");
        var u=new Updates(build,(mirror,path,max,progress)->mirror==Mirror.FIRST?stale:current,
            (file,sha)->fail("Manual check must not install"),pair.getPublic().getEncoded());
        u.start(Mirror.AUTO,false);
        await(u,AVAILABLE);
    }

    @Test void officialReleaseRedirectsStayOnAllowedHttpsHosts() {
        assertEquals("https://github.com/Damomo11/momohub/releases/latest",
            Mirror.OFFICIAL.url("Damomo11/momohub/releases/latest").toString());
        for(Mirror source:List.of(Mirror.OFFICIAL,Mirror.FIRST)) {
            assertTrue(source.allowsRedirect(URI.create("https://release-assets.githubusercontent.com/file")));
            assertFalse(source.allowsRedirect(URI.create("https://release-assets.githubusercontent.com.example.com/file")));
            assertFalse(source.allowsRedirect(URI.create("http://release-assets.githubusercontent.com/file")));
        }
    }

    @Test void stagedInstallerRechecksBothFilesAndBacksUp(@TempDir Path dir) throws Exception {
        Path original=Files.writeString(dir.resolve("momohub.jar"),"original");
        Path pending=Files.write(dir.resolve("new.pending"),jar);
        String expected=Installer.digest(pending), old=Installer.digest(original);
        Files.writeString(pending,"tampered");
        assertThrows(IOException.class,()->Installer.replace(original,pending,expected,old));
        assertEquals("original",Files.readString(original));
        Files.write(pending,jar);
        assertThrows(IOException.class,()->Installer.replace(original,pending,expected,"wrong"));
        Installer.replace(original,pending,expected,old);
        assertEquals("original",Files.readString(dir.resolve("previous.jar.bak")));
        assertArrayEquals(jar,Files.readAllBytes(original));
    }

    @Test void installHelperWaitsForExitThenReplacesOnlyFixture(@TempDir Path dir) throws Exception {
        Path fixture=Files.writeString(dir.resolve("momohub.jar"),"installed");
        Files.write(dir.resolve("download"),jar);
        String cp=Path.of(UpdateTest.class.getProtectionDomain().getCodeSource().getLocation().toURI())
            +File.pathSeparator+Path.of(Installer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var mock=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
            "-cp",cp,MockGame.class.getName(),dir.toString()).inheritIO().start();
        assertTrue(mock.waitFor(25,java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(0,mock.exitValue());
        for(int i=0;i<150 && Files.size(fixture)!=jar.length;i++) Thread.sleep(100);
        assertArrayEquals(jar,Files.readAllBytes(fixture));
        assertEquals("installed",Files.readString(dir.resolve(".momohub/previous.jar.bak")));
    }

    public static class MockGame {
        public static void main(String[] args) throws Exception {
            Path dir=Path.of(args[0]);
            Path installed=dir.resolve("momohub.jar");
            Installer.schedule(installed,dir,Files.readAllBytes(dir.resolve("download")),Installer.digest(dir.resolve("download")));
            Thread.sleep(1200);
            if(!Files.readString(installed).equals("installed")) throw new IllegalStateException("Replaced while running");
        }
    }
}

