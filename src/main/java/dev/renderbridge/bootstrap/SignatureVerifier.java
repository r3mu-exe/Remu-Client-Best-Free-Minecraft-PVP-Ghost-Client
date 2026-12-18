package dev.renderbridge.bootstrap;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public final class SignatureVerifier {
    private static final String PUBLIC_KEY_B64 =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAkzstoFUnkVZ4QcLb06W67vLysPbqSGPXjJrZ0288aKy7C1lfurV6rEDJ3Ng3cMnM0UJn5veegqzqhPzFZ0M1AnQ/mqoltlNNYBSXYReSWSN8AO1XxQj6bMqdZ+bPtqixZRtWYtpUs2HSatInMss1yY7F//qmEXCME2wQPvJqjrHzLTYiTojYLE/CZcwU3ZKusJ4smFZs/tuPh81wop6O5sTkV/7EaqOnMgqvZTCzpmfL8c1wtvcN5ZPrMbi3hlWu6BW/x2Sqdd6/V921fRhFxz6nf6vhvJ/6hp+XLNCFIs/3QTkCXsTY/0RrAxMEdImnyVBBE5YBTpdYPCrUU1jSMwIDAQAB";

    private static final PublicKey KEY = loadKey();

    private SignatureVerifier() {}

    private static PublicKey loadKey() {
        try {
            byte[] der = Base64.getDecoder().decode(PUBLIC_KEY_B64);
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception e) {
            throw new RuntimeException("Failed to load verification key", e);
        }
    }

    public static boolean verify(byte[] data, String signatureB64) {
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(KEY);
            sig.update(data);
            return sig.verify(Base64.getDecoder().decode(signatureB64));
        } catch (Exception e) {
            return false;
        }
    }
}
