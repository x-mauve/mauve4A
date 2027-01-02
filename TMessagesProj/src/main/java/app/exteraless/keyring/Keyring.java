package app.exteraless.keyring;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.os.SystemClock;

import com.google.gson.JsonObject;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.IOException;
import java.nio.CharBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicIntegerArray;

import app.exteraless.accountswitcher.AccountSwitcher;
import app.exteraless.aether.Aether;
import app.exteraless.privacy.DeviceLock;

/**
 * The only way into Keyring for the rest of the app. Call it on the UI thread, where it answers too.
 * Files, keys and every change of them live on one thread of its own, so two changes never cross.
 */
public final class Keyring {

    /** What of the vault a snapshot needs. Replaced, never changed, so the UI thread doesn't wait for the disk. */
    private record View(Set<Long> users, KeyringProtection protection, boolean lockSet) {
    }

    /** An account as it was when something was asked for. Its slot may get another user meanwhile. */
    private record Person(int account, long userId, String name, int logouts) {
    }

    interface Task {
        void run() throws Exception;
    }

    private interface KeyTask {
        void run(VaultKey key) throws Exception;
    }

    // Made at the first use and not with the class, whose rules are tested without Android
    private static final class Holder {
        static final Keyring INSTANCE = new Keyring();
    }

    private final DispatchQueue queue = new DispatchQueue("keyring");
    private final KeyringClock clock = SystemClock::elapsedRealtime;
    private final SecureRandom random = new SecureRandom();
    private final KeyringSession session = new KeyringSession(clock);
    private final ScreenLockKey lockKey = new ScreenLockKey();
    private final PhoneKey phoneKey = new KeystorePhoneKey();
    private final PasswordLock passwordLock = new PasswordLock(Utilities::computePBKDF2, phoneKey, random);
    private final KeyringOpener opener = new KeyringOpener(this, lockKey);
    private final Runnable wipe = session::isOpen;
    private final AtomicIntegerArray logouts = new AtomicIntegerArray(UserConfig.MAX_ACCOUNT_COUNT);

    // Written on the thread of Keyring. Null until the files are read
    private volatile KeyringVault vault;
    private volatile KeyringSettings settings;
    private volatile KeyringHistory history;
    private volatile View view;
    // Only on the thread of Keyring
    private PasswordDelay delay;
    private int clears;

    private Keyring() {
        work(() -> {
        });
    }

    public static Keyring get() {
        return Holder.INSTANCE;
    }

    public static boolean isAvailable() {
        return Aether.isConfigured();
    }

    // ---------- What there is ----------

    /** Never waits. Until the files are read there are no phrases, and {@code keyringDidChange} follows. */
    public KeyringSnapshot snapshot(int account) {
        View view = this.view;
        KeyringSnapshot.Account current = describe(view, account);
        List<KeyringSnapshot.Account> others = new ArrayList<>();
        long last = current.lastEntryAt();
        // Accounts that a passcode hides must not show up on the page of another one, nor when they were used
        for (int other : AccountSwitcher.visibleAccounts()) {
            if (other != account) {
                KeyringSnapshot.Account described = describe(view, other);
                others.add(described);
                last = Math.max(last, described.lastEntryAt());
            }
        }
        if (view == null) {
            return new KeyringSnapshot(current, others, false, KeyringConfirm.EVERY_TIME,
                    KeyringProtection.NONE, KeyringWarning.NONE, last);
        }
        return new KeyringSnapshot(current, others, settings.isPaused(), settings.confirm(), view.protection,
                warning(view.protection != KeyringProtection.NONE, settings.isLost(), view.lockSet), last);
    }

    private KeyringSnapshot.Account describe(View view, int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        // User 0 is a slot without an account, and for the history it means everybody
        if (view == null || userId == 0) {
            return new KeyringSnapshot.Account(account, userId, false, KeyringMode.ASK, 0, 0);
        }
        return new KeyringSnapshot.Account(account, userId, view.users.contains(userId), settings.mode(userId),
                settings.rejectedAt(userId), history.last(userId));
    }

    static KeyringWarning warning(boolean hasVault, boolean lost, boolean lockSet) {
        if (hasVault) {
            return KeyringWarning.NONE;
        }
        if (lost) {
            return lockSet ? KeyringWarning.SAVE_AGAIN : KeyringWarning.LOCK_REMOVED;
        }
        return lockSet ? KeyringWarning.NONE : KeyringWarning.NO_SCREEN_LOCK;
    }

    /** Newest first. */
    public List<KeyringEntry> history() {
        return view == null ? new ArrayList<>() : new ArrayList<>(history.all());
    }

    // ---------- Choices ----------

    public void setMode(long userId, KeyringMode mode) {
        if (userId == 0) {
            return;
        }
        work(() -> {
            settings.setMode(userId, mode);
            changed();
        });
    }

    public void setPaused(boolean paused) {
        if (paused) {
            session.close();
        }
        work(() -> {
            settings.setPaused(paused);
            // Again: a confirmation may have come in between
            session.close();
            changed();
        });
    }

    public void setConfirm(KeyringConfirm confirm) {
        session.close();
        work(() -> {
            settings.setConfirm(confirm);
            session.close();
            changed();
        });
    }

    public void clearHistory() {
        work(() -> {
            history.clear();
            changed();
        });
    }

    // ---------- Phrases. Each of these asks for a confirmation by itself ----------

    /**
     * Without a vault it makes one behind the screen lock, and without a screen lock it saves nothing.
     *
     * @param phrase closed here, whatever happens
     * @param mode   null keeps the one there is
     */
    public void save(BaseFragment from, int account, KeyringPhrase phrase, KeyringMode mode,
                     Utilities.Callback<Boolean> done) {
        Person person = person(account);
        Answer<Boolean> answer = new Answer<>(done, false, phrase::close);
        work(answer, () -> {
            checkLockNow();
            if (person.userId == 0) {
                answer.give(false);
                return;
            }
            String what = formatString(R.string.OEKeyringToSave, person.name);
            if (vault.exists()) {
                withKey(from, what, answer, key -> answer.give(put(key, person, phrase, mode)));
            } else {
                createWithLock(from, what, answer, key -> answer.give(put(key, person, phrase, mode)));
            }
        });
    }

    /** Gives null when it wasn't opened, else a phrase to close. */
    public void show(BaseFragment from, int account, Utilities.Callback<KeyringPhrase> done) {
        Person person = person(account);
        Answer<KeyringPhrase> answer = new Answer<>(done, null, null);
        work(answer, () -> {
            checkLockNow();
            if (!hasPhrase(person)) {
                answer.give(null);
                return;
            }
            withKey(from, formatString(R.string.OEKeyringToShow, person.name), answer,
                    key -> answer.give(phrase(key, person)));
        });
    }

    /** As {@link #show}, but doesn't ask while the last confirmation still counts. Nothing while paused. */
    public void enter(BaseFragment from, int account, Utilities.Callback<KeyringPhrase> done) {
        Person person = person(account);
        Answer<KeyringPhrase> answer = new Answer<>(done, null, null);
        work(answer, () -> {
            checkLockNow();
            if (settings.isPaused() || !hasPhrase(person)) {
                answer.give(null);
                return;
            }
            try (VaultKey key = session.take()) {
                if (key != null) {
                    answer.give(phrase(key, person));
                    return;
                }
            }
            withKey(from, formatString(R.string.OEKeyringToEnter, person.name), answer,
                    key -> answer.give(settings.isPaused() ? null : phrase(key, person)));
        });
    }

    public void remove(BaseFragment from, int account, Utilities.Callback<Boolean> done) {
        Person person = person(account);
        Answer<Boolean> answer = new Answer<>(done, false, null);
        work(answer, () -> {
            checkLockNow();
            if (!hasPhrase(person)) {
                answer.give(false);
                return;
            }
            withKey(from, formatString(R.string.OEKeyringToRemove, person.name), answer, key -> {
                vault.remove(person.userId);
                refresh();
                answer.give(true);
            });
        });
    }

    /**
     * Removes the phrases, the choices, the history and the keys.
     *
     * @param forgotten nobody knows the master password any more, so it isn't asked for. Doesn't get
     *                  around the screen lock
     */
    public void clear(BaseFragment from, boolean forgotten, Utilities.Callback<Boolean> done) {
        Answer<Boolean> answer = new Answer<>(done, false, null);
        work(answer, () -> {
            checkLockNow();
            if (vault.wasBroken()) {
                // It may be whole and only unreadable for now, and nobody could confirm it
                answer.give(false);
            } else if (!vault.exists() || forgotten && vault.protection() == KeyringProtection.MASTER_PASSWORD) {
                clearNow();
                answer.give(true);
            } else {
                withKey(from, getString(R.string.OEKeyringToClear), answer, key -> {
                    clearNow();
                    answer.give(true);
                });
            }
        });
    }

    // ---------- Protection ----------

    /** From the master password to the screen lock. Until the very end the password still works. */
    public void useScreenLock(BaseFragment from, Utilities.Callback<Boolean> done) {
        Answer<Boolean> answer = new Answer<>(done, false, null);
        work(answer, () -> {
            checkLockNow();
            if (vault.protection() != KeyringProtection.MASTER_PASSWORD || !view.lockSet) {
                answer.give(false);
                return;
            }
            String what = getString(R.string.OEKeyringToChange);
            withKey(from, what, answer, opened -> {
                VaultKey key = opened.copy();
                wrapWithLock(from, what, answer, key, wrapped -> {
                    rewrap(key, KeyringProtection.SCREEN_LOCK, wrapped);
                    answer.give(true);
                });
            });
        });
    }

    /** Makes an empty vault, never in place of another one. Wipes the password. */
    public void createMasterPassword(char[] password, Utilities.Callback<Boolean> done) {
        Answer<Boolean> answer = new Answer<>(done, false, () -> Arrays.fill(password, '\0'));
        work(answer, () -> {
            checkLockNow();
            if (vault.exists() || !PasswordLock.isLongEnough(CharBuffer.wrap(password))) {
                answer.give(false);
                return;
            }
            try (VaultKey key = VaultKey.random(random)) {
                JsonObject wrapped = passwordLock.wrap(password, key);
                keepOrDelete(alias(wrapped), () -> vault.create(key, KeyringProtection.MASTER_PASSWORD, wrapped));
            } finally {
                refresh();
            }
            answer.give(true);
        });
    }

    /** Wipes both passwords. */
    public void changeMasterPassword(char[] current, char[] next, Utilities.Callback<KeyringPasswordResult> done) {
        Answer<KeyringPasswordResult> answer = new Answer<>(done,
                KeyringPasswordResult.of(KeyringPasswordResult.Kind.FAILED), () -> {
            Arrays.fill(current, '\0');
            Arrays.fill(next, '\0');
        });
        work(answer, () -> {
            if (!PasswordLock.isLongEnough(CharBuffer.wrap(next))) {
                answer.fail();
                return;
            }
            VaultKey[] opened = new VaultKey[1];
            KeyringPasswordResult result = checkPassword(current, key -> opened[0] = key);
            try (VaultKey key = opened[0]) {
                if (key != null) {
                    rewrap(key, KeyringProtection.MASTER_PASSWORD, passwordLock.wrap(next, key));
                }
            }
            answer.give(result);
        });
    }

    /** Whether the key behind the screen lock is still there. Call it when the page opens. */
    public void checkLock() {
        work(this::checkLockNow);
    }

    /** Call it while the account still has its user. Removing needs no confirmation. */
    public void onLogout(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        // Before the removal is queued: a phrase that is being saved right now must not come after it
        logouts.incrementAndGet(account);
        if (userId == 0) {
            return;
        }
        work(() -> {
            try {
                vault.remove(userId);
            } catch (IOException e) {
                log("remove a phrase", e);
            }
            settings.forget(userId);
            history.forget(userId);
            refresh();
        });
    }

    // ---------- For KeyringOpener, on the thread of Keyring ----------

    KeyringVault vault() {
        return vault;
    }

    /** Runs on the thread of Keyring, after the files are read. */
    void work(Task task) {
        work(new Answer<>(null, null, null), task);
    }

    private void work(Answer<?> answer, Task task) {
        queue.postRunnable(() -> guard(answer, () -> {
            load();
            task.run();
        }));
    }

    void checkLockNow() {
        if (isLost()) {
            forgetLost();
        } else {
            refresh(false);
        }
    }

    private boolean isLost() {
        return vault.protection() == KeyringProtection.SCREEN_LOCK && lockKey.isLost(vault.wrapped());
    }

    /** Only after a {@link LockLostException} about the vault there is now. */
    void forgetLost() {
        String alias = alias(vault.wrapped());
        // First, so that a phone that dies in between still knows why the phrases are gone
        settings.setLost(true);
        session.close();
        vault.delete();
        ScreenLockKey.delete(alias);
        refresh();
    }

    /** Milliseconds until the next try of the master password. */
    long passwordWait() {
        try {
            return delay.left();
        } catch (RuntimeException e) {
            log("save a try", e);
            return 0;
        }
    }

    /** For a thread that may wait. */
    KeyringPasswordResult checkPasswordAndWait(char[] password, Utilities.Callback<VaultKey> opened) {
        FutureTask<KeyringPasswordResult> check = new FutureTask<>(() -> checkPassword(password, opened));
        work(check::run);
        try {
            return check.get();
        } catch (ExecutionException | InterruptedException e) {
            log("check the password", e);
            return KeyringPasswordResult.of(KeyringPasswordResult.Kind.FAILED);
        }
    }

    // ---------- Inside ----------

    private void load() {
        if (view != null) {
            return;
        }
        File directory = new File(ApplicationLoader.applicationContext.getNoBackupFilesDir(), "keyring");
        settings = new KeyringSettings(new KeyringFile(new File(directory, "state.json")));
        history = new KeyringHistory(new KeyringFile(new File(directory, "history.json")));
        vault = new KeyringVault(new KeyringFile(new File(directory, "vault.json")), random);
        delay = new PasswordDelay(settings, clock);
        // Nothing can be using a new key yet, so what the vault doesn't name was left by a process that died
        if (!vault.wasBroken()) {
            ScreenLockKey.deleteAllBut(vault.exists() ? Collections.singleton(alias(vault.wrapped()))
                    : Collections.emptySet());
        }
        refresh();
    }

    private static String alias(JsonObject wrapped) {
        return wrapped.get("alias").getAsString();
    }

    private Person person(int account) {
        UserConfig config = UserConfig.getInstance(account);
        return new Person(account, config.getClientUserId(), UserObject.getUserName(config.getCurrentUser()),
                logouts.get(account));
    }

    private boolean hasPhrase(Person person) {
        return person.userId != 0 && person.logouts == logouts.get(person.account) && vault.users().contains(person.userId);
    }

    private KeyringPhrase phrase(VaultKey key, Person person) throws VaultException {
        return hasPhrase(person) ? vault.get(key, person.userId) : null;
    }

    private boolean put(VaultKey key, Person person, KeyringPhrase phrase, KeyringMode mode) throws Exception {
        if (person.logouts != logouts.get(person.account)) {
            return false;
        }
        vault.put(key, person.userId, phrase);
        settings.setSaved(person.userId, mode);
        refresh();
        return true;
    }

    /** Asks for a confirmation and runs the task with the key, or answers that nothing came of it. */
    private void withKey(BaseFragment from, String what, Answer<?> answer, KeyTask task) {
        opener.open(from, what, opened -> guard(answer, () -> {
            try (VaultKey key = opened) {
                if (key == null) {
                    answer.fail();
                    return;
                }
                remember(key);
                task.run(key);
            }
        }));
    }

    private void createWithLock(BaseFragment from, String what, Answer<?> answer, KeyTask then) throws Exception {
        if (!view.lockSet) {
            answer.fail();
            return;
        }
        int before = clears;
        VaultKey key = VaultKey.random(random);
        wrapWithLock(from, what, answer, key, wrapped -> {
            if (before != clears) {
                // Its key was deleted with the rest
                throw new IOException("cleared");
            }
            try {
                vault.create(key, KeyringProtection.SCREEN_LOCK, wrapped);
            } finally {
                refresh();
            }
            remember(key);
        }, () -> then.run(key));
    }

    private interface WrappedTask {
        void run(JsonObject wrapped) throws Exception;
    }

    private void wrapWithLock(BaseFragment from, String what, Answer<?> answer, VaultKey key, WrappedTask use)
            throws GeneralSecurityException {
        wrapWithLock(from, what, answer, key, use, () -> {
        });
    }

    /** Takes the key. The new key of Keystore stays only when {@code use} went well, {@code then} comes after that. */
    private void wrapWithLock(BaseFragment from, String what, Answer<?> answer, VaultKey key, WrappedTask use, Task then)
            throws GeneralSecurityException {
        ScreenLockKey.Request request;
        try {
            request = lockKey.toWrap();
        } catch (GeneralSecurityException e) {
            key.close();
            throw e;
        }
        opener.confirm(from, what, request, confirmed -> guard(answer, () -> {
            try (VaultKey closing = key) {
                keepOrDelete(request.alias(), () -> {
                    if (!confirmed) {
                        throw new DeclinedException();
                    }
                    use.run(lockKey.wrap(request, closing));
                });
                then.run();
            } catch (DeclinedException e) {
                answer.fail();
            }
        }));
    }

    private static final class DeclinedException extends Exception {
    }

    /** A key of Keystore that the vault doesn't name in the end is of no use. */
    private static void keepOrDelete(String alias, Task task) throws Exception {
        boolean kept = false;
        try {
            task.run();
            kept = true;
        } finally {
            if (!kept) {
                ScreenLockKey.delete(alias);
            }
        }
    }

    private void rewrap(VaultKey key, KeyringProtection protection, JsonObject wrapped) throws Exception {
        String old = alias(vault.wrapped());
        keepOrDelete(alias(wrapped), () -> vault.rewrap(key, protection, wrapped));
        ScreenLockKey.delete(old);
        session.close();
        refresh();
    }

    /** Counts the try before it looks at the password, so killing the app meanwhile doesn't give a free one. */
    private KeyringPasswordResult checkPassword(char[] password, Utilities.Callback<VaultKey> opened) {
        if (vault.protection() != KeyringProtection.MASTER_PASSWORD) {
            return KeyringPasswordResult.of(KeyringPasswordResult.Kind.FAILED);
        }
        VaultKey key;
        try {
            long left = delay.left();
            if (left > 0) {
                return new KeyringPasswordResult(KeyringPasswordResult.Kind.WAIT, left);
            }
            delay.wrong();
            key = passwordLock.unwrap(password, vault.wrapped());
        } catch (VaultException e) {
            long left = delay.left();
            return left > 0 ? new KeyringPasswordResult(KeyringPasswordResult.Kind.WAIT, left)
                    : KeyringPasswordResult.of(KeyringPasswordResult.Kind.WRONG);
        } catch (GeneralSecurityException | RuntimeException e) {
            log("check the password", e);
            return KeyringPasswordResult.of(KeyringPasswordResult.Kind.FAILED);
        }
        try {
            delay.right();
        } catch (RuntimeException e) {
            log("save a try", e);
        }
        opened.run(key);
        return KeyringPasswordResult.of(KeyringPasswordResult.Kind.DONE);
    }

    private void remember(VaultKey key) {
        if (settings.isPaused()) {
            return;
        }
        KeyringConfirm confirm = settings.confirm();
        session.opened(key, confirm);
        queue.cancelRunnable(wipe);
        if (confirm.duration > 0 && confirm != KeyringConfirm.UNTIL_RESTART) {
            queue.postRunnable(wipe, confirm.duration);
        }
    }

    private void clearNow() {
        clears++;
        session.close();
        vault.delete();
        settings.clear();
        history.delete();
        ScreenLockKey.deleteAllBut(Collections.emptySet());
        delay = new PasswordDelay(settings, clock);
        refresh();
    }

    private void refresh() {
        refresh(true);
    }

    /** @param tell also when nothing of the vault has changed */
    private void refresh(boolean tell) {
        View old = view;
        view = new View(Collections.unmodifiableSet(vault.users()), vault.protection(),
                DeviceLock.isSet(ApplicationLoader.applicationContext));
        if (tell || !view.equals(old)) {
            changed();
        }
    }

    private static void changed() {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance()
                .postNotificationName(NotificationCenter.keyringDidChange));
    }

    /** Whoever asked gets an answer, whatever goes wrong. */
    private static void guard(Answer<?> answer, Task task) {
        try {
            task.run();
        } catch (Exception e) {
            log("work", e);
            answer.fail();
        }
    }

    /** Answers on the UI thread, once. */
    private static final class Answer<T> {
        private final Utilities.Callback<T> done;
        private final T failure;
        private final Runnable wipe;
        private boolean given;

        /** @param wipe what to do with the secrets that came with the question, may be null */
        Answer(Utilities.Callback<T> done, T failure, Runnable wipe) {
            this.done = done;
            this.failure = failure;
            this.wipe = wipe;
        }

        void give(T value) {
            synchronized (this) {
                if (given) {
                    return;
                }
                given = true;
            }
            if (wipe != null) {
                wipe.run();
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(() -> done.run(value));
            }
        }

        void fail() {
            give(failure);
        }
    }

    private static void log(String action, Exception e) {
        FileLog.e("keyring: can't " + action + ": " + e.getClass().getName());
    }
}
