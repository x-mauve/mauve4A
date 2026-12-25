package app.exteraless.aether.ui;

import org.telegram.messenger.NotificationCenter;

import app.exteraless.aether.AetherRemovedList;
import app.exteraless.privatechats.PrivateChats;

/** Keeps the list of removed messages of an account up to date, so that every screen shows the same number. */
final class AetherRemovedLoader implements NotificationCenter.NotificationCenterDelegate {

    private final int account;
    private final Runnable onLoaded;
    private AetherRemovedList list;
    private boolean privateFolderOpen;
    private int lastRequest;

    AetherRemovedLoader(int account, Runnable onLoaded) {
        this.account = account;
        this.onLoaded = onLoaded;
    }

    /** Null until it is known. */
    AetherRemovedList list() {
        return list;
    }

    /** The first list comes with {@link #load}, which every return to the screen calls. */
    void start() {
        NotificationCenter center = NotificationCenter.getInstance(account);
        center.addObserver(this, NotificationCenter.aetherSyncDidChange);
        center.addObserver(this, NotificationCenter.dialogsNeedReload);
    }

    void stop() {
        NotificationCenter center = NotificationCenter.getInstance(account);
        center.removeObserver(this, NotificationCenter.aetherSyncDidChange);
        center.removeObserver(this, NotificationCenter.dialogsNeedReload);
        lastRequest++;
    }

    void load() {
        int request = ++lastRequest;
        privateFolderOpen = PrivateChats.getInstance(account).isOpen();
        AetherRemovedList.load(account, loaded -> {
            // An answer from before the private folder closed would still have its chats
            if (request == lastRequest) {
                list = loaded;
                onLoaded.run();
            }
        });
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        // The chat list says so often that it has changed. Here only the private folder matters
        if (id != NotificationCenter.dialogsNeedReload || privateFolderOpen != PrivateChats.getInstance(account).isOpen()) {
            load();
        }
    }
}
