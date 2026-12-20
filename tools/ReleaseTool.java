import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;

/** Run from the project root with Java 25. The private key never enters the resources directory. */
public final class ReleaseTool {
    public static void main(String[] args) throws Exception {
        Path pub=Path.of("src/main/resources/momohub.pub");
        Path secret=Path.of(".signing/momohub.pk8");
        if (args.length==1 && args[0].equals("init")) {
            if(Files.exists(pub) || Files.exists(secret)) throw new IllegalStateException("Signing identity already exists");
            KeyPair pair=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Files.createDirectories(secret.getParent());
            Files.write(secret,pair.getPrivate().getEncoded(),StandardOpenOption.CREATE_NEW);
            Files.write(pub,pair.getPublic().getEncoded(),StandardOpenOption.CREATE_NEW);
            return;
        }
        if(args.length!=4) throw new IllegalArgumentException("Expected jar, repository, Minecraft version, mod version");
        Path jar=Path.of(args[0]);
        if(!args[3].matches("(0|[1-9][0-9]{0,7})(\\.(0|[1-9][0-9]{0,7})){2}")) throw new IllegalArgumentException("Expected x.y.z");
        String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
        String payload=String.join("\n",args[1],args[2],args[3],sha,Long.toString(Files.size(jar)));
        Signature sig=Signature.getInstance("Ed25519");
        KeyFactory factory=KeyFactory.getInstance("Ed25519");
        sig.initSign(factory.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(secret))));
        sig.update(payload.getBytes(StandardCharsets.US_ASCII));
        byte[] signature=sig.sign();
        sig.initVerify(factory.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(pub))));
        sig.update(payload.getBytes(StandardCharsets.US_ASCII));
        if(!sig.verify(signature)) throw new SignatureException("Signing key does not match the embedded public key");
        Files.writeString(jar.resolveSibling("momohub-"+args[2]+".txt"),payload+"\n"+Base64.getEncoder().encodeToString(signature)+"\n");
    }
}
