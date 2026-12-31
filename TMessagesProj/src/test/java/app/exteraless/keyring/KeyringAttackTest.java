package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/** Tries to lose, swap or guess what the vault keeps. */
public class KeyringAttackTest {

    private static final String PHRASE = "test phrase";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final SecureRandom random = new SecureRandom();
    private final VaultKey key = VaultKey.random(random);
    private File file;
    private KeyringVault vault;

    @Before
    public void makeVault() throws Exception {
        file = new File(folder.getRoot(), "vault.json");
        vault = open();
        vault.create(key, KeyringProtection.SCREEN_LOCK, new JsonObject());
        put(vault, 1, PHRASE);
    }

    /** Too many open files, for example: the vault is whole, only this start of the app couldn't read it. */
    @Test
    public void aFileThatCouldntBeReadOnceIsntReplaced() throws Exception {
        File aside = new File(folder.getRoot(), "aside");
        assertTrue(file.renameTo(aside));
        assertTrue(file.mkdir());
        KeyringVault unlucky = open();
        assertTrue(unlucky.wasBroken());
        assertTrue(file.delete());
        assertTrue(aside.renameTo(file));

        VaultKey other = VaultKey.random(random);
        assertThrows(IOException.class,
                () -> unlucky.create(other, KeyringProtection.SCREEN_LOCK, new JsonObject()));
        for (KeyringVault each : new KeyringVault[]{unlucky, open()}) {
            assertTrue(each.exists());
            assertFalse(each.wasBroken());
            assertEquals(PHRASE, get(each, 1));
        }
    }

    /** Killed at any byte of the temporary file, the next start finds the old vault. */
    @Test
    public void aWriteCutAnywhereLosesNothing() throws Exception {
        byte[] whole = Files.readAllBytes(file.toPath());
        File temporary = new File(file.getPath() + ".tmp");
        for (int length = 0; length <= whole.length; length++) {
            Files.write(temporary.toPath(), Arrays.copyOf(whole, length));
            assertEquals(PHRASE, get(open(), 1));
        }
        KeyringVault next = open();
        put(next, 2, PHRASE);
        assertEquals(Set.of(1L, 2L), open().users());
        assertFalse(temporary.exists());
    }

    /** The IDs share digits, so a context glued together carelessly would match. */
    @Test
    public void aRecordOpensOnlyForItsAccount() throws Exception {
        long[] users = {1, 11, 111, -1, 0, Long.MAX_VALUE};
        String record = new KeyringFile(file).read().getAsJsonObject("phrases").get("1").toString();
        JsonObject data = new KeyringFile(file).read();
        for (long user : users) {
            data.getAsJsonObject("phrases").add(Long.toString(user),
                    JsonParser.parseString(record));
        }
        // The check is sealed with the same key and must not pass for a phrase
        data.getAsJsonObject("phrases").add("7", data.get("check"));
        new KeyringFile(file).write(data, null);
        KeyringVault moved = open();
        assertEquals(PHRASE, get(moved, 1));
        for (long user : new long[]{11, 111, -1, 0, Long.MAX_VALUE, 7}) {
            assertThrows(VaultException.class, () -> moved.get(key, user));
        }
    }

    @Test
    public void aClosedKeyOrPhraseWritesNothing() throws Exception {
        String before = content();
        VaultKey closed = key.copy();
        closed.close();
        KeyringPhrase gone = KeyringPhrase.of(PHRASE);
        gone.close();
        assertThrows(IllegalStateException.class, () -> vault.put(closed, 1, KeyringPhrase.of("other")));
        assertThrows(IllegalStateException.class, () -> vault.put(key, 1, gone));
        assertThrows(IllegalStateException.class,
                () -> vault.rewrap(closed, KeyringProtection.MASTER_PASSWORD, new JsonObject()));
        assertEquals(before, content());
        assertEquals(PHRASE, get(vault, 1));
    }

    /** A Keystore that wraps badly would lock the vault for good, and it would show only on the next use. */
    @Test
    public void aPhoneKeyThatWrapsBadlyLocksNothing() {
        FakePhoneKey phoneKey = new FakePhoneKey();
        PhoneKey bad = new PhoneKey() {
            @Override
            public String create() {
                return phoneKey.create();
            }

            @Override
            public JsonObject wrap(String alias, byte[] data) throws GeneralSecurityException {
                byte[] changed = data.clone();
                changed[changed.length / 2] ^= 1;
                return phoneKey.wrap(alias, changed);
            }

            @Override
            public byte[] unwrap(String alias, JsonObject wrapped) throws GeneralSecurityException {
                return phoneKey.unwrap(alias, wrapped);
            }

            @Override
            public void delete(String alias) {
                phoneKey.delete(alias);
            }
        };
        PasswordLock lock = new PasswordLock((password, salt, iterations) -> {
            byte[] derived = new byte[64];
            Arrays.fill(derived, (byte) 1);
            return derived;
        }, bad, random);
        assertThrows(GeneralSecurityException.class, () -> lock.wrap("test password".toCharArray(), key));
        assertTrue(phoneKey.keys.isEmpty());
    }

    /** Restarts after every try, waits as little as it is told, and moves the clock both ways. */
    @Test
    public void restartingDoesntMakeGuessingFaster() {
        int[] savedWrong = {0};
        long[] savedWait = {0};
        long[] now = {5_000_000};
        PasswordDelay.Memory memory = new PasswordDelay.Memory() {
            @Override
            public int wrongPasswords() {
                return savedWrong[0];
            }

            @Override
            public long passwordWait() {
                return savedWait[0];
            }

            @Override
            public void setPasswords(int wrong, long waitMillis) {
                savedWrong[0] = wrong;
                savedWait[0] = waitMillis;
            }
        };
        long waited = 0;
        for (int i = 0; i < 20; i++) {
            PasswordDelay delay = new PasswordDelay(memory, () -> now[0]);
            // Reading the time left again and again must not eat the wait
            for (int j = 0; j < 100; j++) {
                delay.left();
            }
            // A clock that goes back only makes it longer
            now[0] -= 1000;
            assertTrue(delay.left() == 0 || delay.left() == savedWait[0] + 1000);
            now[0] += 1000;
            long left = delay.left();
            waited += left;
            now[0] += left;
            assertEquals(0, delay.left());
            delay.wrong();
            now[0] = i % 2 == 0 ? 0 : 9_000_000;
        }
        // 30 to 1920 seconds, then an hour for each of the rest; the last wait isn't sat out
        assertEquals((30 + 60 + 120 + 240 + 480 + 960 + 1920 + 8 * 3600) * 1000L, waited);
    }

    @Test
    public void manyThreadsLoseNoPhrase() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            long user = 100 + i;
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    for (int j = 0; j < 10; j++) {
                        put(vault, user, PHRASE + user);
                        assertEquals(PHRASE + user, get(vault, user));
                        vault.rewrap(key, KeyringProtection.SCREEN_LOCK, new JsonObject());
                    }
                } catch (Throwable e) {
                    failure.set(e);
                }
            });
            threads.add(thread);
            thread.start();
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join();
        }
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        assertEquals(7, open().users().size());
    }

    /** Closing while others take: a copy is whole, never half wiped. */
    @Test
    public void theSessionNeverGivesAHalfWipedKey() throws Exception {
        KeyringSession session = new KeyringSession(() -> 0);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread taker = new Thread(() -> {
            try {
                for (int i = 0; i < 20_000; i++) {
                    try (VaultKey copy = session.take()) {
                        if (copy != null) {
                            assertArrayEquals(key.bytes(), copy.bytes());
                        }
                    }
                }
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        taker.start();
        while (taker.isAlive()) {
            session.opened(key, KeyringConfirm.UNTIL_RESTART);
            session.close();
        }
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    private KeyringVault open() {
        return new KeyringVault(new KeyringFile(file), random);
    }

    private void put(KeyringVault to, long userId, String text) throws Exception {
        try (KeyringPhrase phrase = KeyringPhrase.of(text)) {
            to.put(key, userId, phrase);
        }
    }

    private String get(KeyringVault from, long userId) throws VaultException {
        try (KeyringPhrase phrase = from.get(key, userId)) {
            return phrase.toText();
        }
    }

    private String content() throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}
