package app.exteraless.aether;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;

import java.util.function.BooleanSupplier;

import app.exteraless.privatechats.PrivateChats;

/** Keeps the list of removed messages of an account up to date, so that every screen shows the same number. UI thread. */
public final class AetherRemovedLoader {

    interface Source {
        void load(Utilities.Callback<AetherRemovedList> done);
    }

    private final Source source;
    private final BooleanSupplier isFolderOpen;
    private final Runnable onChanged;
    private final NotificationCenter.NotificationCenterDelegate observer = (id, account, args) -> {
        if (id == NotificationCenter.dialogsNeedReload) {
            onChatsChanged();
        } else {
            load();
        }
    };
    private AetherRemovedList list;
    /** Whether the private folder was open when the list was asked for. */
    private boolean folderWasOpen;
    private int lastRequest;

    public AetherRemovedLoader(int account, Runnable onChanged) {
        this(done -> AetherRemovedList.load(account, done), PrivateChats.getInstance(account)::isOpen, onChanged);
    }

    AetherRemovedLoader(Source source, BooleanSupplier isFolderOpen, Runnable onChanged) {
        this.source = source;
        this.isFolderOpen = isFolderOpen;
        this.onChanged = onChanged;
    }

    /** Null until it is known. */
    public AetherRemovedList list() {
        return list;
    }

    /** The first list comes with {@link #load}, which every return to the screen calls. */
    public void start(NotificationCenter center) {
        center.addObserver(observer, NotificationCenter.aetherSyncDidChange);
        center.addObserver(observer, NotificationCenter.dialogsNeedReload);
    }

    public void stop(NotificationCenter center) {
        center.removeObserver(observer, NotificationCenter.aetherSyncDidChange);
        center.removeObserver(observer, NotificationCenter.dialogsNeedReload);
        cancel();
    }

    void cancel() {
        lastRequest++;
    }

    public void load() {
        int request = ++lastRequest;
        folderWasOpen = isFolderOpen.getAsBoolean();
        source.load(loaded -> {
            if (request != lastRequest) {
                return;
            }
            if (folderWasOpen != isFolderOpen.getAsBoolean()) {
                load();
            } else if (loaded.isCounted || list == null) {
                list = loaded;
                onChanged.run();
            }
        });
    }

    /** The chat list says so often that it has changed. Here only the private folder matters: its chats must be gone at once. */
    void onChatsChanged() {
        if (folderWasOpen != isFolderOpen.getAsBoolean()) {
            list = null;
            onChanged.run();
            load();
        }
    }
}
