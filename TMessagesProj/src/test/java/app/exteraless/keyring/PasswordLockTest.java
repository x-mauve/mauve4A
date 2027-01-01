package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import okio.ByteString;

public class PasswordLockTest {

    private static final String PASSWORD = " test password ";

    private final SecureRandom random = new SecureRandom();
    private final FakePhoneKey phoneKey = new FakePhoneKey();
    private final VaultKey key = VaultKey.random(random);
    private final List<byte[]> passwords = new ArrayList<>();
    private final List<byte[]> derived = new ArrayList<>();
    private final List<Integer> iterations = new ArrayList<>();
    private final PasswordLock lock = new PasswordLock(this::derive, phoneKey, random);

    @Test
    public void opensWithTheSamePassword() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        assertOpens(PASSWORD, wrapped);
        assertEquals(List.of(PasswordLock.ITERATIONS, PasswordLock.ITERATIONS), iterations);
        assertEquals("password", wrapped.get("kind").getAsString());
        assertEquals("pbkdf2-sha512", wrapped.get("kdf").getAsString());
        assertEquals(210_000, wrapped.get("iterations").getAsInt());
        assertEquals(16, ByteString.decodeBase64(wrapped.get("salt").getAsString()).size());
    }

    @Test
    public void aComposedAndADecomposedPasswordAreOne() throws Exception {
        assertOpens("pa\u0301ssword", wrap("p\u00e1ssword"));
        assertOpens("p\u00e1ssword", wrap("pa\u0301ssword"));
    }

    @Test
    public void aWrongPasswordIsAVaultException() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        for (String wrong : new String[]{"test password", " test password", " Test password "}) {
            assertThrows(VaultException.class, () -> lock.unwrap(wrong.toCharArray(), wrapped));
        }
    }

    @Test
    public void withoutThePhoneKeyThePasswordIsntEnough() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        PasswordLock elsewhere = new PasswordLock(this::derive, new FakePhoneKey(), random);
        assertThrows(GeneralSecurityException.class, () -> elsewhere.unwrap(PASSWORD.toCharArray(), wrapped));
        phoneKey.delete(wrapped.get("alias").getAsString());
        assertThrows(GeneralSecurityException.class, () -> lock.unwrap(PASSWORD.toCharArray(), wrapped));
    }

    @Test
    public void aPhoneKeyThatFailsForAMomentIsntLost() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        phoneKey.failsForAMoment = true;
        assertThrows(ProviderException.class, () -> lock.unwrap(PASSWORD.toCharArray(), wrapped));
    }

    @Test
    public void everyWrapHasItsOwnSaltAndAlias() throws Exception {
        JsonObject first = wrap(PASSWORD);
        JsonObject second = wrap(PASSWORD);
        for (String field : new String[]{"salt", "alias", "n", "d"}) {
            assertNotEquals(field, first.get(field), second.get(field));
        }
        assertOpens(PASSWORD, first);
        assertOpens(PASSWORD, second);
    }

    @Test
    public void refusesWeakParametersFromTheFile() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        passwords.clear();
        for (int weak : new int[]{99_999, 1, 0, -1}) {
            JsonObject changed = wrapped.deepCopy();
            changed.addProperty("iterations", weak);
            assertRefused(changed);
        }
        for (int length : new int[]{0, 15}) {
            JsonObject changed = wrapped.deepCopy();
            changed.addProperty("salt", ByteString.of(new byte[length]).base64());
            assertRefused(changed);
        }
        JsonObject otherKdf = wrapped.deepCopy();
        otherKdf.addProperty("kdf", "md5");
        assertRefused(otherKdf);
        for (String field : new String[]{"kdf", "iterations", "salt", "alias", "n", "d"}) {
            JsonObject changed = wrapped.deepCopy();
            changed.remove(field);
            assertRefused(changed);
        }
        // Nothing was derived with them
        assertTrue(passwords.isEmpty());
    }

    @Test
    public void readsTheIterationsFromTheFile() throws Exception {
        JsonObject changed = wrap(PASSWORD);
        changed.addProperty("iterations", 100_000);
        assertThrows(VaultException.class, () -> lock.unwrap(PASSWORD.toCharArray(), changed));
        assertEquals(List.of(210_000, 100_000), iterations);
    }

    @Test
    public void countsCharactersNotUnits() {
        assertFalse(PasswordLock.isLongEnough("🔑".repeat(7)));
        assertTrue(PasswordLock.isLongEnough("🔑".repeat(8)));
        assertFalse(PasswordLock.isLongEnough("1234567"));
        assertTrue(PasswordLock.isLongEnough("1234567 "));
        assertFalse(PasswordLock.isLongEnough("a\u0301".repeat(4)));
    }

    @Test
    public void wipesThePasswordBytes() throws Exception {
        JsonObject wrapped = wrap(PASSWORD);
        lock.unwrap(PASSWORD.toCharArray(), wrapped).close();
        assertThrows(VaultException.class, () -> lock.unwrap("wrong password".toCharArray(), wrapped));
        phoneKey.failsToWrap = true;
        assertThrows(GeneralSecurityException.class, () -> wrap(PASSWORD));
        assertEquals(4, passwords.size());
        assertEquals(4, derived.size());
        for (byte[] each : passwords) {
            assertArrayEquals(new byte[each.length], each);
        }
        for (byte[] each : derived) {
            assertArrayEquals(new byte[64], each);
        }
    }

    @Test
    public void wipesThePasswordBytesWhenTheKdfThrows() {
        PasswordLock failing = new PasswordLock((password, salt, count) -> {
            passwords.add(password);
            throw new IllegalStateException("test");
        }, phoneKey, random);
        assertThrows(IllegalStateException.class, () -> failing.wrap(PASSWORD.toCharArray(), key));
        assertArrayEquals(new byte[PASSWORD.length()], passwords.get(0));
        assertTrue(phoneKey.keys.isEmpty());
    }

    @Test
    public void aFailedWrapLeavesNoPhoneKey() {
        phoneKey.failsToWrap = true;
        assertThrows(GeneralSecurityException.class, () -> wrap(PASSWORD));
        assertTrue(phoneKey.keys.isEmpty());
    }

    @Test
    public void aKdfThatFailedLocksNothing() {
        // The native one leaves its buffer as it was
        for (byte[] result : new byte[][]{new byte[64], new byte[16], null}) {
            PasswordLock failing = new PasswordLock((password, salt, count) -> result, phoneKey, random);
            assertThrows(GeneralSecurityException.class, () -> failing.wrap(PASSWORD.toCharArray(), key));
        }
    }

    private JsonObject wrap(String password) throws GeneralSecurityException {
        return lock.wrap(password.toCharArray(), key);
    }

    private void assertOpens(String password, JsonObject wrapped) throws Exception {
        try (VaultKey opened = lock.unwrap(password.toCharArray(), wrapped)) {
            assertArrayEquals(key.bytes(), opened.bytes());
        }
    }

    private void assertRefused(JsonObject wrapped) {
        assertThrows(GeneralSecurityException.class, () -> lock.unwrap(PASSWORD.toCharArray(), wrapped));
    }

    private byte[] derive(byte[] password, byte[] salt, int count) {
        passwords.add(password);
        iterations.add(count);
        try {
            PBEKeySpec spec = new PBEKeySpec(new String(password, StandardCharsets.UTF_8).toCharArray(),
                    salt, count, 512);
            byte[] result = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512").generateSecret(spec).getEncoded();
            derived.add(result);
            return result;
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }
}
