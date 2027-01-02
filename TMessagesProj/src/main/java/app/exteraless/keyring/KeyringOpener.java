package app.exteraless.keyring;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;

import java.security.GeneralSecurityException;

import app.exteraless.keyring.ui.KeyringPasswordDialog;

/** Turns "I need the vault key for this" into a prompt or a dialog. Works on the thread of Keyring. */
final class KeyringOpener {

    private final Keyring keyring;
    private final ScreenLockKey lockKey;
    /** UI thread only. Two taps in a row must not ask twice. */
    private boolean asking;

    KeyringOpener(Keyring keyring, ScreenLockKey lockKey) {
        this.keyring = keyring;
        this.lockKey = lockKey;
    }

    /**
     * @param what why it is needed, a text like {@code OEKeyringToShow}
     * @param done once, on the thread of Keyring, with a key to close or null when the vault wasn't opened
     */
    void open(BaseFragment from, CharSequence what, Utilities.Callback<VaultKey> done) {
        switch (keyring.vault().protection()) {
            case SCREEN_LOCK:
                openWithLock(from, what, done);
                break;
            case MASTER_PASSWORD:
                openWithPassword(from, what, done);
                break;
            default:
                done.run(null);
        }
    }

    /** Asks for the screen lock. {@code done}: once, on the thread of Keyring. */
    void confirm(BaseFragment from, CharSequence what, ScreenLockKey.Request request, KeyringPrompt.Done done) {
        AndroidUtilities.runOnUIThread(() -> {
            if (asking) {
                keyring.work(() -> done.run(false));
                return;
            }
            asking = true;
            KeyringPrompt.ask(from == null ? null : from.getParentActivity(), what, request, confirmed -> {
                asking = false;
                keyring.work(() -> done.run(confirmed));
            });
        });
    }

    private void openWithLock(BaseFragment from, CharSequence what, Utilities.Callback<VaultKey> done) {
        ScreenLockKey.Request request;
        try {
            request = lockKey.toUnwrap(keyring.vault().wrapped());
        } catch (LockLostException e) {
            keyring.forgetLost();
            done.run(null);
            return;
        } catch (GeneralSecurityException e) {
            log(e);
            done.run(null);
            return;
        }
        confirm(from, what, request, confirmed -> done.run(confirmed ? unwrap(request) : null));
    }

    private VaultKey unwrap(ScreenLockKey.Request request) {
        try {
            return lockKey.unwrap(request);
        } catch (LockLostException e) {
            // Looks again: the vault may have another key by now, or none
            keyring.checkLockNow();
        } catch (VaultException | GeneralSecurityException e) {
            log(e);
        }
        return null;
    }

    private void openWithPassword(BaseFragment from, CharSequence what, Utilities.Callback<VaultKey> done) {
        long wait = keyring.passwordWait();
        AndroidUtilities.runOnUIThread(() -> {
            if (asking) {
                keyring.work(() -> done.run(null));
                return;
            }
            asking = true;
            Opened opened = new Opened();
            KeyringPasswordDialog.show(from, what, wait,
                    password -> keyring.checkPasswordAndWait(password, opened::keep),
                    () -> keyring.clear(from, true, null),
                    confirmed -> {
                        asking = false;
                        VaultKey key = opened.close(confirmed);
                        keyring.work(() -> done.run(key));
                    });
        });
    }

    /** The key between the check of the password and the end of the dialog, which may come first. */
    private static final class Opened {
        private VaultKey key;
        private boolean closed;

        synchronized void keep(VaultKey key) {
            if (closed) {
                key.close();
            } else {
                this.key = key;
            }
        }

        /** Null unless confirmed: the password may have been checked just when the person cancelled. */
        synchronized VaultKey close(boolean confirmed) {
            closed = true;
            VaultKey kept = key;
            key = null;
            if (!confirmed && kept != null) {
                kept.close();
                return null;
            }
            return kept;
        }
    }

    private static void log(Exception e) {
        FileLog.e("keyring: can't open the vault: " + e.getClass().getName());
    }
}
