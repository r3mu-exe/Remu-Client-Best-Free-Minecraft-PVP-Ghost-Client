package dev.renderbridge.bootstrap;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * TLS with certificate pinning for the auth worker.
 *
 * <p>The pins are <b>SHA-256 SPKI</b> values, the same string
 * {@code openssl x509 -pubkey | openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | openssl base64}
 * prints. A chain is accepted when <b>any</b> of its certificates matches <b>any</b> pin, on top
 * of the normal trust-store validation - so a local proxy with a user-installed root still cannot
 * speak for the auth server.
 *
 * <p><b>Never pin one leaf.</b> This started as a single constant and that constant was the leaf
 * certificate Cloudflare served at the time; on 2026-09-30 05:02 UTC Cloudflare re-issued it,
 * every client died with {@code TLS pin mismatch} inside {@link Bootstrapper#tryLoad()} before it
 * could log a single line (the DLL download failed first, so the game just never opened its GUI),
 * and the only cure was a new loader jar. A leaf lives ~90 days; the WE1 intermediate and the GTS
 * root under it live for years, and nothing but Cloudflare can serve a valid certificate for
 * {@code *.workers.dev}, so pinning the hierarchy keeps the protection and survives the rotation.
 */
public final class TlsSecurity {
    private static final String[] PINS = {
        // Google Trust Services "WE1" - the CA that issues this worker's leaf, valid to 2029-02-20.
        "kIdp6NNEd8wsugYyyIYFsi1ylMCED3hZbSR8ZFsa/A4=",
        // "GTS Root R4", valid to 2028-01-28 - covers WE1 itself being replaced inside the hierarchy.
        "mEflZT5enoR1FuXLgYYGqnVEoZvmf9c2bVBpiOjYQ0c=",
        // The leaf Cloudflare has been serving since 2026-09-30, kept so a chain that arrives
        // without its intermediate still verifies.
        "H46AEh+bNdvEquJJYVG9JcEm0wDRWgbvqu0SlUEcsyM=",
    };

    private static final SSLContext CONTEXT = create();

    private TlsSecurity() {}

    public static SSLContext sslContext() {
        return CONTEXT;
    }

    /** The pinned SPKI hashes, base64. Read by TlsSecurityTest so the table cannot quietly shrink. */
    static String[] pins() {
        return PINS.clone();
    }

    /** True when {@code spki} (a SHA-256 of an X.509 SubjectPublicKeyInfo) is one of {@code pins}. */
    static boolean matchesAnyPin(String[] pins, byte[] spki) {
        for (String pin : pins) {
            if (MessageDigest.isEqual(Base64.getDecoder().decode(pin), spki)) return true;
        }
        return false;
    }

    /**
     * The any-certificate rule: a chain verifies when <b>some</b> certificate in it is pinned.
     *
     * <p>That is what lets a re-issued leaf keep working while its CA is the pinned one, which is
     * the whole difference between a rotation nobody notices and the 2026-09-30 outage.
     */
    static boolean chainMatchesPins(String[] pins, List<byte[]> chainSpkis) {
        for (byte[] spki : chainSpkis) {
            if (matchesAnyPin(pins, spki)) return true;
        }
        return false;
    }

    /** The SHA-256 of a public key's SubjectPublicKeyInfo, i.e. what the pins above are made of. */
    static byte[] spkiOf(PublicKey key) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
    }

    /** The pin for {@code key}, in the form the table above is written in. */
    static String pinFor(PublicKey key) throws Exception {
        return Base64.getEncoder().encodeToString(spkiOf(key));
    }

    private static SSLContext create() {
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new PinningTrustManager()}, null);
            return ctx;
        } catch (Exception e) {
            throw new RuntimeException("Failed to init SSL context", e);
        }
    }

    private static final class PinningTrustManager implements X509TrustManager {
        private final X509TrustManager defaultTm;

        PinningTrustManager() {
            try {
                TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tmf.init((KeyStore) null);
                X509TrustManager found = null;
                for (TrustManager tm : tmf.getTrustManagers()) {
                    if (tm instanceof X509TrustManager) {
                        found = (X509TrustManager) tm;
                        break;
                    }
                }
                if (found == null) throw new RuntimeException("No default trust manager");
                defaultTm = found;
            } catch (Exception e) {
                throw new RuntimeException("Failed to load default trust manager", e);
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            defaultTm.checkClientTrusted(chain, authType);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            defaultTm.checkServerTrusted(chain, authType);
            List<byte[]> spkis = new ArrayList<>(chain.length);
            for (X509Certificate cert : chain) {
                try {
                    spkis.add(spkiOf(cert.getPublicKey()));
                } catch (Exception e) {
                    throw new CertificateException("Failed to compute pin", e);
                }
            }
            if (!chainMatchesPins(PINS, spkis)) throw new CertificateException("TLS pin mismatch");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return defaultTm.getAcceptedIssuers();
        }
    }
}
