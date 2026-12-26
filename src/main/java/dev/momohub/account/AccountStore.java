package dev.momohub.account;

import com.google.gson.Gson;
import com.sun.jna.platform.win32.Crypt32Util;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One opaque file per account. Listing profiles never opens the inner refresh grant. */
public final class AccountStore {
    public record Profile(UUID id, String name, boolean persisted) {}
    private record Saved(UUID id, String name, String protectedGrant) {}
    private static final Gson JSON = new Gson();
    private final Path directory;
    private final boolean windows = System.getProperty("os.name", "").startsWith("Windows");
    private final Map<UUID, Profile> profiles = new LinkedHashMap<>();
    private final Map<UUID, Path> files = new HashMap<>();
    private final Map<UUID, String> temporary = new HashMap<>();
    private volatile boolean readError;

    public AccountStore(Path directory) {
        this.directory = directory;
        if (!windows || !Files.isDirectory(directory)) return;
        // Prefer the new format if an interrupted migration left both copies.
        load("*.mha");
        load("*.json");
    }

    private void load(String glob) {
        try (var entries = Files.newDirectoryStream(directory, glob)) {
            for (Path file : entries) {
                try {
                    Saved saved = read(file);
                    if (saved.id == null || !saved.name.matches("[a-zA-Z0-9_]{1,16}") || saved.protectedGrant.isBlank())
                        throw new IOException();
                    if (files.putIfAbsent(saved.id, file) == null) {
                        profiles.put(saved.id, new Profile(saved.id, saved.name, true));
                        if (file.equals(legacy(saved.id))) write(saved);
                    } else if (file.equals(legacy(saved.id))) {
                        // The new envelope was committed before shutdown. Never use a stale legacy grant.
                        Files.deleteIfExists(file);
                    } else readError = true;
                } catch (IOException | RuntimeException | LinkageError damaged) { readError = true; }
            }
        } catch (IOException error) { readError = true; }
    }

    public boolean readError() { return readError; }
    public boolean supportsSaving() { return windows; }
    public synchronized List<Profile> list() { return List.copyOf(profiles.values()); }
    public synchronized Profile find(UUID id) { return profiles.get(id); }

    private Path legacy(UUID id) { return directory.resolve(id + ".json"); }

    private Saved read(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 256 * 1024)
            throw new IOException();
        String name = file.getFileName().toString();
        if (name.endsWith(".json")) {
            UUID id = UUID.fromString(name.substring(0, name.length() - 5));
            if (!file.equals(legacy(id))) throw new IOException();
            Saved old = JSON.fromJson(Files.readString(file), Saved.class);
            return new Saved(id, old.name, old.protectedGrant);
        }
        return JSON.fromJson(unprotect(Files.readAllBytes(file)), Saved.class);
    }

    private static String unprotect(byte[] ciphertext) {
        byte[] data = Crypt32Util.cryptUnprotectData(ciphertext);
        try { return new String(data, UTF_8); }
        finally { Arrays.fill(data, (byte) 0); }
    }

    private static byte[] protect(String value) {
        byte[] data = value.getBytes(UTF_8);
        try { return Crypt32Util.cryptProtectData(data); }
        finally { Arrays.fill(data, (byte) 0); }
    }

    synchronized String grant(UUID id) throws IOException {
        if (!profiles.containsKey(id)) throw new IOException();
        if (temporary.containsKey(id)) return temporary.get(id);
        try {
            Saved saved = read(files.get(id));
            if (!id.equals(saved.id)) throw new IOException();
            return unprotect(Base64.getDecoder().decode(saved.protectedGrant));
        } catch (RuntimeException | LinkageError error) { throw new IOException(); }
    }

    private void write(Saved saved) throws IOException {
        byte[] envelope = protect(JSON.toJson(saved));
        UUID id = saved.id;
        Files.createDirectories(directory);
        Path target = files.get(id);
        if (target == null || target.equals(legacy(id))) target = directory.resolve(UUID.randomUUID() + ".mha");
        Path tmp = Files.createTempFile(directory, "login-", ".tmp");
        try {
            Files.write(tmp, envelope);
            if (!saved.equals(read(tmp))) throw new IOException();
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            files.put(id, target);
            Files.deleteIfExists(legacy(id));
        } finally { Files.deleteIfExists(tmp); }
    }

    synchronized boolean save(UUID id, String name, String grant, boolean remember) {
        if (grant == null || grant.isBlank()) throw new IllegalArgumentException();
        if (!remember && !forgetFiles(id)) return false;
        boolean persisted = false;
        if (windows && remember) {
            try {
                String encrypted = Base64.getEncoder().encodeToString(protect(grant));
                write(new Saved(id, name, encrypted));
                persisted = true;
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                // Never fall back to a plaintext file. Report old records that could not be replaced.
                if (files.containsKey(id)) readError = true;
            }
        }
        if (persisted) temporary.remove(id);
        else temporary.put(id, grant);
        profiles.put(id, new Profile(id, name, persisted));
        return true;
    }

    private boolean forgetFiles(UUID id) {
        try {
            Path file = files.get(id);
            if (file != null) {
                Files.deleteIfExists(legacy(id));
                if (!file.equals(legacy(id))) Files.deleteIfExists(file);
                files.remove(id);
            }
            return true;
        } catch (IOException | SecurityException error) { return false; }
    }

    public synchronized boolean sessionOnly(UUID id) {
        Profile profile = profiles.get(id);
        if (profile == null) return false;
        try { return save(id, profile.name, grant(id), false); }
        catch (IOException error) { return false; }
    }

    public synchronized boolean remove(UUID id) {
        if (!forgetFiles(id)) return false;
        temporary.remove(id);
        profiles.remove(id);
        return true;
    }
}
