package dev.momohub.vault;

/** Stable identity of a vault block within a server and dimension. */
public record VaultKey(String server, String dimension, int x, int y, int z) {
    public static String localWorld(java.nio.file.Path root) {
        String path=root.toAbsolutePath().normalize().toString();
        return "local:"+java.util.UUID.nameUUIDFromBytes(path.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
