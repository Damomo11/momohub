package dev.momohub.vault;

/** A scanned vault block. {@code ominous} distinguishes 不祥宝库 from 普通宝库. */
public record VaultTarget(VaultKey key, boolean ominous) {
}
