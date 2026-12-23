package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Before;
import org.junit.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The vectors are the server's and frozen: when one fails, the client is wrong. */
public class AetherSignerTest {

    private final List<JsonObject> requests = new ArrayList<>();
    private final List<JsonObject> responses = new ArrayList<>();
    private PrivateKey privateKey;
    private PublicKey publicKey;

    @Before
    public void readVectors() throws Exception {
        JsonObject vectors;
        try (Reader reader = new InputStreamReader(
                AetherSignerTest.class.getResourceAsStream("vectors.json"), StandardCharsets.UTF_8)) {
            vectors = JsonParser.parseReader(reader).getAsJsonObject();
        }
        for (JsonElement vector : vectors.getAsJsonArray("requests")) {
            requests.add(vector.getAsJsonObject());
        }
        for (JsonElement vector : vectors.getAsJsonArray("responses")) {
            responses.add(vector.getAsJsonObject());
        }
        JsonObject key = vectors.getAsJsonObject("key");
        privateKey = KeyFactory.getInstance("EC").generatePrivate(
                new PKCS8EncodedKeySpec(Base64.getDecoder().decode(text(key, "private_pkcs8"))));
        publicKey = AetherSigner.parsePublicKey(text(key, "public_spki"));
    }

    private static String text(JsonObject vector, String name) {
        return vector.get(name).getAsString();
    }

    private static byte[] bytes(JsonObject vector, String name) {
        return text(vector, name).getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void buildsTheSameStringsAsTheServer() {
        assertEquals(3, requests.size());
        assertEquals(2, responses.size());
        for (JsonObject v : requests) {
            assertEquals(text(v, "signed"), AetherSigner.requestString(text(v, "method"), text(v, "path"),
                    bytes(v, "body"), text(v, "time"), text(v, "nonce"), text(v, "key_id")));
        }
        for (JsonObject v : responses) {
            assertEquals(text(v, "signed"), AetherSigner.answerString(v.get("status").getAsInt(),
                    text(v, "path"), text(v, "nonce"), bytes(v, "body")));
        }
    }

    @Test
    public void acceptsTheServersSignatures() {
        for (JsonObject v : requests) {
            assertTrue(text(v, "name"), AetherSigner.verify(publicKey, text(v, "signed"), text(v, "signature")));
        }
        for (JsonObject v : responses) {
            assertTrue(text(v, "name"), AetherSigner.verify(publicKey, text(v, "signed"), text(v, "signature")));
        }
    }

    @Test
    public void refusesAChangedAnswer() {
        JsonObject v = responses.get(0);
        int status = v.get("status").getAsInt();
        String path = text(v, "path");
        String nonce = text(v, "nonce");
        byte[] body = bytes(v, "body");
        byte[] otherBody = text(v, "body").replace("active", "blocked").getBytes(StandardCharsets.UTF_8);
        String signature = text(v, "signature");
        assertTrue(AetherSigner.verify(publicKey, AetherSigner.answerString(status, path, nonce, body), signature));
        assertFalse(AetherSigner.verify(publicKey, AetherSigner.answerString(status, path, nonce, otherBody), signature));
        assertFalse(AetherSigner.verify(publicKey, AetherSigner.answerString(403, path, nonce, body), signature));
        assertFalse(AetherSigner.verify(publicKey, AetherSigner.answerString(status, path + "/x", nonce, body), signature));
        assertFalse(AetherSigner.verify(publicKey, AetherSigner.answerString(status, path, "EBESExQVFhcYGRobHB0eHw", body), signature));
    }

    @Test
    public void refusesGarbageInsteadOfASignature() {
        String signed = text(responses.get(0), "signed");
        assertFalse(AetherSigner.verify(publicKey, signed, null));
        assertFalse(AetherSigner.verify(publicKey, signed, ""));
        assertFalse(AetherSigner.verify(publicKey, signed, "not base64"));
        assertFalse(AetherSigner.verify(publicKey, signed, "AAAA"));
    }

    @Test
    public void verifiesItsOwnSignature() throws Exception {
        String signature = AetherSigner.sign(privateKey, "text\nпривет");
        assertTrue(AetherSigner.verify(publicKey, "text\nпривет", signature));
        assertFalse(AetherSigner.verify(publicKey, "text\nпривет!", signature));
    }

    @Test
    public void refusesAKeyOnAnotherCurve() throws Exception {
        for (String curve : new String[]{"secp384r1", "secp521r1"}) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec(curve));
            String key = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPublic().getEncoded());
            assertThrows(GeneralSecurityException.class, () -> AetherSigner.parsePublicKey(key));
        }
    }

    @Test
    public void refusesABrokenKey() {
        assertThrows(GeneralSecurityException.class, () -> AetherSigner.parsePublicKey("not base64"));
        assertThrows(GeneralSecurityException.class, () -> AetherSigner.parsePublicKey("AAAA"));
    }

    @Test
    public void noncesLookRightAndDiffer() {
        Set<String> nonces = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String nonce = AetherSigner.newNonce();
            assertTrue(nonce, nonce.matches("[A-Za-z0-9_-]{22}"));
            nonces.add(nonce);
        }
        assertEquals(1000, nonces.size());
    }

    @Test
    public void understandsTheKeysOfThePhone() throws Exception {
        AetherKeys keys = new FakeKeys();
        PublicKey key = AetherSigner.parsePublicKey(keys.create(1));
        assertTrue(AetherSigner.verify(key, "text", AetherSigner.sign(keys.get(1), "text")));
    }
}
