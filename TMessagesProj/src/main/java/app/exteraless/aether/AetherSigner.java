package app.exteraless.aether;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;

import okio.ByteString;

/**
 * What Aether Native signs and how: ECDSA P-256 over SHA-256 of a few lines of text.
 * The server's vectors in the tests are frozen, so the strings here can't change either.
 */
final class AetherSigner {

    private static final String ALGORITHM = "SHA256withECDSA";
    private static final int NONCE_BYTES = 16;
    private static final int P256_FIELD_BITS = 256;
    private static final BigInteger P256_ORDER =
            new BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16);

    private static final SecureRandom random = new SecureRandom();

    private AetherSigner() {
    }

    /** @param path with its query, exactly as sent; @param deviceId empty while registering */
    static String requestString(String method, String path, byte[] body, String time, String nonce, String deviceId) {
        return method + '\n' + path + '\n' + sha256(body) + '\n' + time + '\n' + nonce + '\n' + deviceId;
    }

    /** @param nonce the request's, which ties the answer to it */
    static String answerString(int status, String path, String nonce, byte[] body) {
        return status + "\n" + path + '\n' + nonce + '\n' + sha256(body);
    }

    /** Returns the DER signature in Base64. */
    static String sign(PrivateKey key, String text) throws GeneralSecurityException {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initSign(key);
            signature.update(text.getBytes(StandardCharsets.UTF_8));
            return ByteString.of(signature.sign()).base64();
        } catch (RuntimeException e) {
            // Android Keystore reports its own trouble with unchecked exceptions
            throw new GeneralSecurityException(e);
        }
    }

    /** False for anything broken too: whoever asks can't trust the text either way. */
    static boolean verify(PublicKey key, String text, String signature) {
        ByteString bytes = signature != null ? ByteString.decodeBase64(signature) : null;
        if (bytes == null) {
            return false;
        }
        try {
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(key);
            verifier.update(text.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(bytes.toByteArray());
        } catch (GeneralSecurityException | RuntimeException e) {
            return false;
        }
    }

    /** Reads a SubjectPublicKeyInfo in Base64. Only P-256 keys pass. */
    static PublicKey parsePublicKey(String base64) throws GeneralSecurityException {
        ByteString bytes = ByteString.decodeBase64(base64);
        if (bytes == null) {
            throw new GeneralSecurityException("not Base64");
        }
        PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(bytes.toByteArray()));
        ECParameterSpec curve = ((ECPublicKey) key).getParams();
        if (curve.getCurve().getField().getFieldSize() != P256_FIELD_BITS || !P256_ORDER.equals(curve.getOrder())) {
            throw new GeneralSecurityException("not a P-256 key");
        }
        return key;
    }

    static String newNonce() {
        byte[] bytes = new byte[NONCE_BYTES];
        random.nextBytes(bytes);
        // Okio pads, the contract doesn't
        return ByteString.of(bytes).base64Url().replace("=", "");
    }

    private static String sha256(byte[] body) {
        return ByteString.of(body).sha256().hex();
    }
}
