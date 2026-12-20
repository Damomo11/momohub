package dev.momohub.update;

import dev.momohub.BuildInfo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/** The mirror is a transport only. A release is trusted only after signature verification. */
record Release(String version, String sha256, int bytes) {
    static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final String VERSION = "(0|[1-9][0-9]{0,7})\\.(0|[1-9][0-9]{0,7})\\.(0|[1-9][0-9]{0,7})";

    static Release verify(byte[] manifest, BuildInfo build, byte[] key) throws GeneralSecurityException, IOException {
        String[] lines = new String(manifest, StandardCharsets.US_ASCII).strip().split("\\R");
        if (lines.length != 6) throw new IOException("Invalid manifest");
        Signature sig = Signature.getInstance("Ed25519");
        sig.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(key)));
        sig.update(String.join("\n",Arrays.copyOf(lines,5)).getBytes(StandardCharsets.US_ASCII));
        if (!sig.verify(Base64.getDecoder().decode(lines[5]))) throw new SignatureException("Untrusted manifest");
        if (!lines[0].equals(build.repository()) || !lines[1].equals(build.minecraft())
            || !lines[2].matches(VERSION) || !lines[3].matches("[a-f0-9]{64}") || !lines[4].matches("[0-9]{1,8}"))
            throw new SignatureException("Wrong release target");
        int size = Integer.parseInt(lines[4]);
        if (size < 1 || size > MAX_BYTES) throw new IOException("Invalid release size");
        return new Release(lines[2],lines[3],size);
    }

    boolean newerThan(String current) {
        if (!current.matches(VERSION)) throw new IllegalArgumentException("Invalid installed version");
        return Arrays.compare(parts(version),parts(current)) > 0;
    }

    private static int[] parts(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    void validate(byte[] jar) throws GeneralSecurityException {
        if (jar.length != bytes || !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jar)).equals(sha256))
            throw new SignatureException("Invalid release hash");
    }
}
