package dev.momohub.vault;

/** Stable identity of a vault block within a server and dimension. */
public record VaultKey(String server, String dimension, int x, int y, int z) {
}
