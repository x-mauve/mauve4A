package app.exteraless.keyring;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.telegram.messenger.FileLog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What Keyring remembers besides phrases, in state.json. Thread safe. Reading never waits for the
 * disk, because the chat reads it on the UI thread.
 */
final class KeyringSettings implements PasswordDelay.Memory {

    private record Account(KeyringMode mode, boolean offers, long rejectedAt) {
        static final Account DEFAULT = new Account(KeyringMode.ASK, true, 0);
    }

    private final KeyringFile file;
    private final Map<Long, Account> accounts = new ConcurrentHashMap<>();
    private volatile boolean paused;
    private volatile KeyringConfirm confirm = KeyringConfirm.EVERY_TIME;
    private volatile boolean lost;
    private volatile int wrongPasswords;
    private volatile long passwordWait;

    KeyringSettings(KeyringFile file) {
        this.file = file;
        JsonObject data;
        try {
            data = file.read();
        } catch (Exception e) {
            log("read", e);
            return;
        }
        if (data != null) {
            load(data);
        }
    }

    /** ASK when nothing was chosen. */
    KeyringMode mode(long userId) {
        return account(userId).mode;
    }

    synchronized void setMode(long userId, KeyringMode mode) {
        Account old = account(userId);
        accounts.put(userId, new Account(mode, old.offers, old.rejectedAt));
        write();
    }

    boolean isPaused() {
        return paused;
    }

    synchronized void setPaused(boolean paused) {
        this.paused = paused;
        write();
    }

    KeyringConfirm confirm() {
        return confirm;
    }

    synchronized void setConfirm(KeyringConfirm confirm) {
        this.confirm = confirm;
        write();
    }

    /** Whether to offer saving a phrase that was typed by hand. */
    boolean offers(long userId) {
        return account(userId).offers;
    }

    synchronized void setOffers(long userId, boolean offers) {
        Account old = account(userId);
        accounts.put(userId, new Account(old.mode, offers, old.rejectedAt));
        write();
    }

    /** When Aether didn't accept the saved phrase, 0 if it never did so. */
    long rejectedAt(long userId) {
        return account(userId).rejectedAt;
    }

    synchronized void setRejected(long userId, long time) {
        Account old = account(userId);
        accounts.put(userId, new Account(old.mode, old.offers, time));
        write();
    }

    /** The phrases are gone together with the screen lock. */
    boolean isLost() {
        return lost;
    }

    synchronized void setLost(boolean lost) {
        this.lost = lost;
        write();
    }

    @Override
    public int wrongPasswords() {
        return wrongPasswords;
    }

    @Override
    public long passwordWait() {
        return passwordWait;
    }

    /** @throws UncheckedIOException it isn't on the disk, so restarting the app would forget the try */
    @Override
    public synchronized void setPasswords(int wrong, long waitMillis) {
        wrongPasswords = wrong;
        passwordWait = waitMillis;
        if (!write()) {
            throw new UncheckedIOException(new IOException("can't save the try"));
        }
    }

    /** A phrase was saved: what was wrong with the old one is over. A mode of null keeps the one there is. */
    synchronized void setSaved(long userId, KeyringMode mode) {
        accounts.put(userId, new Account(mode != null ? mode : account(userId).mode, true, 0));
        lost = false;
        write();
    }

    synchronized void forget(long userId) {
        if (accounts.remove(userId) != null) {
            write();
        }
    }

    synchronized void clear() {
        accounts.clear();
        paused = false;
        confirm = KeyringConfirm.EVERY_TIME;
        lost = false;
        wrongPasswords = 0;
        passwordWait = 0;
        file.delete();
    }

    private Account account(long userId) {
        return accounts.getOrDefault(userId, Account.DEFAULT);
    }

    private void load(JsonObject data) {
        paused = read(data, "paused", JsonElement::getAsBoolean, false);
        confirm = read(data, "confirm", e -> KeyringConfirm.valueOf(e.getAsString()), KeyringConfirm.EVERY_TIME);
        lost = read(data, "lost", JsonElement::getAsBoolean, false);
        wrongPasswords = read(data, "wrongPasswords", JsonElement::getAsInt, 0);
        passwordWait = read(data, "passwordWait", JsonElement::getAsLong, 0L);
        JsonObject saved = read(data, "accounts", JsonElement::getAsJsonObject, new JsonObject());
        for (String key : saved.keySet()) {
            try {
                long userId = Long.parseLong(key);
                JsonObject account = saved.getAsJsonObject(key);
                accounts.put(userId, new Account(
                        read(account, "mode", e -> KeyringMode.valueOf(e.getAsString()), KeyringMode.ASK),
                        read(account, "offers", JsonElement::getAsBoolean, true),
                        read(account, "rejectedAt", JsonElement::getAsLong, 0L)));
            } catch (RuntimeException e) {
                log("read an account of", e);
            }
        }
    }

    /** A value that a newer version wrote, or a broken one, mustn't take the rest with it. */
    private static <T> T read(JsonObject from, String name, Function<JsonElement, T> as, T otherwise) {
        JsonElement value = from.get(name);
        if (value == null) {
            return otherwise;
        }
        try {
            return as.apply(value);
        } catch (RuntimeException e) {
            return otherwise;
        }
    }

    private boolean write() {
        JsonObject data = new JsonObject();
        data.addProperty("paused", paused);
        data.addProperty("confirm", confirm.name());
        data.addProperty("lost", lost);
        data.addProperty("wrongPasswords", wrongPasswords);
        data.addProperty("passwordWait", passwordWait);
        JsonObject saved = new JsonObject();
        accounts.forEach((userId, account) -> {
            JsonObject one = new JsonObject();
            one.addProperty("mode", account.mode.name());
            one.addProperty("offers", account.offers);
            one.addProperty("rejectedAt", account.rejectedAt);
            saved.add(Long.toString(userId), one);
        });
        data.add("accounts", saved);
        try {
            file.write(data, null);
            return true;
        } catch (Exception e) {
            log("write", e);
            return false;
        }
    }

    private static void log(String action, Exception e) {
        FileLog.e("keyring: can't " + action + " the settings: " + e.getClass().getName());
    }
}
