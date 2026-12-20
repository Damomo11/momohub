package dev.momohub.update;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import static java.nio.file.StandardCopyOption.*;

/** Runs from its own class file, so the game jar can be replaced on Windows after the JVM exits. */
public final class Installer {
    static void schedule(Path installed, Path mods, byte[] data, String sha) throws IOException {
        if (installed == null || !Files.isRegularFile(installed,LinkOption.NOFOLLOW_LINKS)
            || !installed.getFileName().toString().endsWith(".jar") || !Files.isSameFile(installed.getParent(),mods))
            throw new IOException("Expected a standalone MomoHub jar in mods");
        Path work=Files.createDirectories(mods.resolve(".momohub"));
        Path helper=work.resolve(Installer.class.getName().replace('.','/')+".class");
        Files.createDirectories(helper.getParent());
        try (var stream=Installer.class.getResourceAsStream("Installer.class")) {
            Files.copy(stream,helper,REPLACE_EXISTING);
        }
        Path pending=Files.createTempFile(work,"release-",".pending");
        Files.write(pending,data);
        String java=System.getProperty("os.name").startsWith("Windows")?"javaw.exe":"java";
        var args=List.of(Path.of(System.getProperty("java.home"),"bin",java).toString(),
            "-cp",work.toAbsolutePath().toString(),Installer.class.getName(),
            Long.toString(ProcessHandle.current().pid()),installed.toAbsolutePath().toString(),
            pending.toAbsolutePath().toString(),sha,digest(installed));
        new ProcessBuilder(args).redirectErrorStream(true).redirectOutput(work.resolve("install.log").toFile()).start();
    }

    public static void main(String[] args) throws Exception {
        ProcessHandle.of(Long.parseLong(args[0])).ifPresent(p -> p.onExit().join());
        Path installed=Path.of(args[1]), pending=Path.of(args[2]);
        for(int i=0;i<20;i++) {
            try {
                replace(installed,pending,args[3],args[4]);
                return;
            } catch (AccessDeniedException busy) {
                Thread.sleep(500);
            }
        }
        throw new IOException("The installed jar is still in use");
    }

    static void replace(Path installed, Path pending, String expected, String old) throws IOException {
        if (!Files.isRegularFile(installed,LinkOption.NOFOLLOW_LINKS) || !Files.isRegularFile(pending,LinkOption.NOFOLLOW_LINKS)
            || !digest(installed).equals(old) || !digest(pending).equals(expected)) throw new IOException("Files changed after staging");
        Files.copy(installed,pending.resolveSibling("previous.jar.bak"),REPLACE_EXISTING);
        Files.move(pending,installed,ATOMIC_MOVE,REPLACE_EXISTING);
    }

    static String digest(Path path) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
