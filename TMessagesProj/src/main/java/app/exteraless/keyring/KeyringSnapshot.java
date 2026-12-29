package app.exteraless.keyring;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the page shows. Never changes. */
public record KeyringSnapshot(Account current, List<Account> others, boolean paused,
                              KeyringConfirm confirm, KeyringProtection protection,
                              KeyringWarning warning, long lastEntryAt) {   // 0 for none

    public record Account(int account, long userId, boolean saved, KeyringMode mode,
                          long rejectedAt, long lastEntryAt) {
    }

    public KeyringSnapshot {
        others = Collections.unmodifiableList(new ArrayList<>(others));
    }

    public boolean hasPhrases() {
        if (current.saved()) {
            return true;
        }
        for (Account account : others) {
            if (account.saved()) {
                return true;
            }
        }
        return false;
    }
}
