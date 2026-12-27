package dev.momohub.account;

import com.google.gson.Gson;
import com.sun.jna.platform.win32.Crypt32Util;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One opaque file per account. Listing profiles never opens the inner refresh grant. */
public final class AccountStore {
    public record Profile(UUID id, String name, boolean persisted, boolean offline) {}
    private record Saved(UUID id, String name, String protectedGrant) {}
    private static final Gson JSON = new Gson();
    private final Path directory;
    private final boolean windows = System.getProperty("os.name", "").startsWith("Windows");
    private final Map<UUID, Profile> profiles = new LinkedHashMap<>();
    private final Map<UUID, Path> files = new HashMap<>();
    private final Map<UUID, String> temporary = new HashMap<>();
    private final List<UUID> order = new ArrayList<>();
    private volatile boolean readError;

    public AccountStore(Path directory) {
        this.directory = directory;
        if (!Files.isDirectory(directory)) return;
        // Prefer the new format if an interrupted migration left both copies.
        if (windows) {
            load("*.mha");
            load("*.json");
        } else load("*.offline");
        Path orderFile = directory.resolve("order.dat");
        if (Files.isRegularFile(orderFile)) {
            try {
                byte[] data = Files.readAllBytes(orderFile);
                String[] ids = JSON.fromJson(windows ? unprotect(data) : new String(data, UTF_8), String[].class);
                for (String value : ids) order.add(UUID.fromString(value));
            } catch (IOException | RuntimeException | LinkageError damaged) { readError = true; }
        }
        List<UUID> loaded = list().stream().map(Profile::id).toList();
        order.clear();
        order.addAll(loaded);
    }

    private void load(String glob) {
        try (var entries = Files.newDirectoryStream(directory, glob)) {
            for (Path file : entries) {
                try {
                    Saved saved = read(file);
                    boolean offline = saved.protectedGrant == null;
                    if (saved.id == null || !validName(saved.name)
                        || (offline ? !saved.id.equals(offlineId(saved.name)) : saved.protectedGrant.isBlank())
                        || (file.equals(legacy(saved.id)) && offline) || (!windows && !offline))
                        throw new IOException();
                    if (files.putIfAbsent(saved.id, file) == null) {
                        profiles.put(saved.id, new Profile(saved.id, saved.name, true, offline));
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
    public synchronized List<Profile> list() {
        Set<UUID> ids = new LinkedHashSet<>(order);
        profiles.values().stream().sorted(Comparator.comparing(Profile::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Profile::id)).map(Profile::id).forEach(ids::add);
        return ids.stream().map(profiles::get).filter(Objects::nonNull).toList();
    }
    public synchronized Profile find(UUID id) { return profiles.get(id); }

    public static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{1,16}");
    }

    public static UUID offlineId(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(UTF_8));
    }

    public synchronized Profile addOffline(String name) {
        if (!validName(name)) throw new IllegalArgumentException("Invalid player name");
        UUID id = offlineId(name);
        Profile profile = profiles.get(id);
        if (profile != null) return profile.offline() ? profile : null;
        boolean persisted = true;
        try { write(new Saved(id, name, null)); }
        catch (IOException | RuntimeException | LinkageError unavailable) {
            readError = true;
            persisted = false;
        }
        profile = new Profile(id, name, persisted, true);
        putProfile(profile);
        return profile;
    }

    public synchronized boolean swap(UUID first, UUID second) {
        List<UUID> ids = new ArrayList<>(list().stream().map(Profile::id).toList());
        int from = ids.indexOf(first), to = ids.indexOf(second);
        if (from < 0 || to < 0 || from == to) return true;
        Collections.swap(ids, from, to);
        order.clear();
        order.addAll(ids);
        return saveOrder();
    }

    private boolean saveOrder() {
        try {
            Path file = directory.resolve("order.dat");
            List<String> ids = order.stream().filter(files::containsKey).map(UUID::toString).toList();
            if (ids.isEmpty()) Files.deleteIfExists(file);
            else {
                String json = JSON.toJson(ids);
                writeFile(file, windows ? protect(json) : json.getBytes(UTF_8));
            }
            return true;
        } catch (IOException | RuntimeException | LinkageError unavailable) {
            readError = true;
            return false;
        }
    }

    private void putProfile(Profile profile) {
        Profile before = profiles.get(profile.id());
        if (before == null) {
            List<UUID> existing = list().stream().map(Profile::id).toList();
            order.clear();
            order.addAll(existing);
            order.add(profile.id());
        }
        profiles.put(profile.id(), profile);
        if (before == null || before.persisted() != profile.persisted()) saveOrder();
    }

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
        byte[] data = Files.readAllBytes(file);
        return JSON.fromJson(windows ? unprotect(data) : new String(data, UTF_8), Saved.class);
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
        Profile profile = profiles.get(id);
        if (profile == null || profile.offline()) throw new IOException();
        if (temporary.containsKey(id)) return temporary.get(id);
        try {
            Saved saved = read(files.get(id));
            if (!id.equals(saved.id)) throw new IOException();
            return unprotect(Base64.getDecoder().decode(saved.protectedGrant));
        } catch (RuntimeException | LinkageError error) { throw new IOException(); }
    }

    private void write(Saved saved) throws IOException {
        String json = JSON.toJson(saved);
        byte[] envelope = windows ? protect(json) : json.getBytes(UTF_8);
        UUID id = saved.id;
        Files.createDirectories(directory);
        Path target = files.get(id);
        if (target == null || target.equals(legacy(id)))
            target = directory.resolve(UUID.randomUUID() + (windows ? ".mha" : ".offline"));
        Path tmp = Files.createTempFile(directory, "login-", ".tmp");
        try {
            Files.write(tmp, envelope);
            if (!saved.equals(read(tmp))) throw new IOException();
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            files.put(id, target);
            Files.deleteIfExists(legacy(id));
        } finally { Files.deleteIfExists(tmp); }
    }

    private void writeFile(Path target, byte[] data) throws IOException {
        Files.createDirectories(directory);
        Path tmp = Files.createTempFile(directory, "order-", ".tmp");
        try {
            Files.write(tmp, data);
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    synchronized boolean save(UUID id, String name, String grant, boolean remember) {
        if (grant == null || grant.isBlank()) throw new IllegalArgumentException();
        Profile existing = profiles.get(id);
        if (existing != null && existing.offline()) return false;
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
        putProfile(new Profile(id, name, persisted, false));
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
        if (profile == null || profile.offline()) return false;
        try { return save(id, profile.name, grant(id), false); }
        catch (IOException error) { return false; }
    }

    public synchronized boolean remove(UUID id) {
        if (!forgetFiles(id)) return false;
        temporary.remove(id);
        profiles.remove(id);
        if (order.remove(id)) saveOrder();
        return true;
    }
}
