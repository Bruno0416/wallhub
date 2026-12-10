import java.io.FileInputStream;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.HexFormat;

/**
 * Validates a keystore without ever printing secrets. Run as: java KeyProbe.java
 * Inputs come ONLY from environment variables: KS_PATH, KS_PASS, KS_ALIAS, KEY_PASS.
 * Prints CERT_SHA256=<hex> on success.
 * Exit codes: 0 ok, 2 usage, 3 cannot open keystore / bad store password, 4 alias missing,
 * 5 bad key password / no private key.
 */
public class KeyProbe {
    public static void main(String[] args) throws Exception {
        String path = System.getenv("KS_PATH");
        String storePass = System.getenv("KS_PASS");
        String alias = System.getenv("KS_ALIAS");
        String keyPass = System.getenv("KEY_PASS");
        if (path == null || storePass == null || alias == null || keyPass == null) {
            System.err.println("missing KS_PATH/KS_PASS/KS_ALIAS/KEY_PASS");
            System.exit(2);
        }
        KeyStore ks = null;
        Exception last = null;
        for (String type : new String[] {"PKCS12", "JKS"}) {
            try (FileInputStream f = new FileInputStream(path)) {
                KeyStore k = KeyStore.getInstance(type);
                k.load(f, storePass.toCharArray());
                ks = k;
                break;
            } catch (Exception e) {
                last = e;
            }
        }
        if (ks == null) {
            System.err.println("cannot open keystore (wrong store password or unsupported format): "
                    + last.getClass().getSimpleName());
            System.exit(3);
        }
        if (!ks.containsAlias(alias)) {
            System.err.println("key alias not found in keystore");
            System.exit(4);
        }
        Key key;
        try {
            key = ks.getKey(alias, keyPass.toCharArray());
        } catch (Exception e) {
            System.err.println("cannot recover key (wrong key password): " + e.getClass().getSimpleName());
            System.exit(5);
            return;
        }
        if (key == null) {
            System.err.println("alias has no private key entry");
            System.exit(5);
        }
        Certificate cert = ks.getCertificate(alias);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
        System.out.println("CERT_SHA256=" + HexFormat.of().formatHex(digest));
    }
}
