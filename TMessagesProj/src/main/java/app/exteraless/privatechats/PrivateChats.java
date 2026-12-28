package app.exteraless.privatechats;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ChatsWidgetProvider;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.ContactsWidgetProvider;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FeedWidgetProvider;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * Chats that show up only in a private folder, opened with an ID that its owner chose. Lists,
 * counters and everything else that shows chats ask this class what to leave out.
 */
public final class PrivateChats {

    /** Folder id of the open private folder. Local only, it must never reach the server. */
    public static final int FOLDER_ID = -1;

    // Left out of the cloud backup and of the settings export on purpose
    private static final String PREFS_NAME = "mauve_private_chats";
    // A file of its own: a damaged file is read as an empty one
    private static final String COPY_PREFS_NAME = "mauve_private_chats_copy";
    private static final String KEY_FOLDERS = "folders_";
    private static final String KEY_DAMAGED = "damaged_";
    private static final String KEY_SECRET_CHATS = "secret_chats_";
    private static final String KEY_SHOWN_IN_SAVED = "shown_in_saved_";

    private static final long SERVICE_NOTIFICATIONS = 777000;

    private static final long IDLE_CHECK_INTERVAL_MS = 30_000;

    private static final PrivateChats[] instances = new PrivateChats[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < instances.length; i++) {
            instances[i] = new PrivateChats(i);
        }
    }

    // Only one folder is open at a time, whatever the account
    private static PrivateChats openInstance;
    // Phrase checks are slow on purpose and shouldn't wait for other background work
    private static DispatchQueue phraseQueue;
    private static Runnable pendingUnlock;
    /** How many times the screen went off. A check that was running then must not open the folder. */
    private static int closings;
    private static final Runnable idleCheck = PrivateChats::checkIdle;

    private final int account;
    private final PrivateFolderSession session = new PrivateFolderSession(SystemClock::elapsedRealtime);
    private volatile Data data;
    private int screens;

    /** Belongs to a Telegram user: an account slot can be given to another one. */
    private static final class Data {
        final long userId;
        final PrivateFolderStore store;
        /** Secret chat ids to their users. Only for hidden users, and only on this device. */
        volatile Map<Integer, Long> secretChats;
        volatile boolean shownInSaved;
        /** What contacts, notifications and the like were last updated for. UI thread only. */
        Set<Long> appliedDialogs;

        Data(long userId, PrivateFolderStore store, Map<Integer, Long> secretChats) {
            this.userId = userId;
            this.store = store;
            this.secretChats = secretChats;
            appliedDialogs = hiddenDialogs();
        }

        Set<Long> hiddenDialogs() {
            final Set<Long> result = new HashSet<>(store.hiddenPeers());
            for (Integer secretChatId : secretChats.keySet()) {
                result.add(DialogObject.makeEncryptedDialogId(secretChatId));
            }
            if (userId != 0 && SavedMessages.isHidden()) {
                result.add(userId);
            }
            return result;
        }
    }

    private static final class PrefsStorage implements PrivateFolderStore.Storage {
        private final String key;
        private final String damagedKey;

        PrefsStorage(long userId) {
            key = KEY_FOLDERS + userId;
            damagedKey = KEY_DAMAGED + userId;
        }

        @Override
        public String read() {
            return prefs().getString(key, null);
        }

        @Override
        public void write(String json) {
            prefs().edit().putString(key, json).apply();
        }

        @Override
        public String readCopy() {
            return copyPrefs().getString(key, null);
        }

        @Override
        public void writeCopy(String json) {
            copyPrefs().edit().putString(key, json).apply();
        }

        @Override
        public void keepDamaged(String text) {
            prefs().edit().putString(damagedKey, text).apply();
        }
    }

    private static final Data EMPTY = new Data(0, new PrivateFolderStore(new PrivateFolderStore.Storage() {
        @Override
        public String read() {
            return null;
        }

        @Override
        public void write(String json) {
        }

        @Override
        public String readCopy() {
            return null;
        }

        @Override
        public void writeCopy(String json) {
        }

        @Override
        public void keepDamaged(String text) {
        }
    }, () -> {}), Collections.emptyMap());

    private PrivateChats(int account) {
        this.account = account;
    }

    public static PrivateChats getInstance(int account) {
        return instances[account];
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static SharedPreferences copyPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(COPY_PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Loads on first use and synchronously: in a cold process that is the first push. */
    private Data data() {
        final UserConfig config = UserConfig.getInstance(account);
        final Data current = data;
        if (current != null && current.userId == config.clientUserId) {
            return current;
        }
        final long userId = config.getClientUserId();
        if (userId == 0) {
            return EMPTY;
        }
        synchronized (this) {
            if (data == null || data.userId != userId) {
                final Data loaded = new Data(userId, new PrivateFolderStore(new PrefsStorage(userId), this::onHiddenChatsChanged),
                        readSecretChats(userId));
                loaded.shownInSaved = prefs().getBoolean(KEY_SHOWN_IN_SAVED + userId, false);
                data = loaded;
                if (loaded.store.wasRestored()) {
                    // The list of secret chats was in the same file
                    onHiddenChatsChanged();
                }
            }
            return data;
        }
    }

    public boolean isActive() {
        return !data().store.hiddenPeers().isEmpty() || SavedMessages.isHidden();
    }

    /** Only the folders that the user keeps in the list. */
    public List<PrivateFolder> listedFolders() {
        return data().store.listed();
    }

    /** By the ID that the user chose, null when no folder has it. */
    public PrivateFolder findFolder(String id) {
        return data().store.findByHandle(id);
    }

    /** Folders made before IDs open by their phrase alone. */
    public boolean hasOldFolders() {
        return data().store.hasOldFolders();
    }

    /** Null when none is open. */
    public PrivateFolder openFolder() {
        final String folderId = session.openFolderId();
        return folderId == null ? null : data().store.folder(folderId);
    }

    /** The name of the open folder, or a title that suits any. */
    public String openFolderTitle() {
        final PrivateFolder folder = openFolder();
        return folder == null || folder.name == null ? LocaleController.getString(R.string.OEPrivateChatsFolder) : folder.name;
    }

    /** In a private folder, or hidden Saved Messages. Safe on any thread. */
    public boolean isHidden(long dialogId) {
        return isPrivate(dialogId)
                || dialogId != 0 && dialogId == data().userId && SavedMessages.isHidden();
    }

    /** In a private folder. Safe on any thread. Secret chats are hidden together with their user. */
    public boolean isPrivate(long dialogId) {
        final Data current = data();
        return contains(current, current.store.hiddenPeers(), dialogId);
    }

    /** Left out of the Chats tab in Saved Messages. */
    public boolean isHiddenInSaved(long dialogId) {
        return !data().shownInSaved && isPrivate(dialogId);
    }

    public boolean hidesInSaved() {
        return !data().shownInSaved;
    }

    /** For all folders of the account. */
    public void setHidesInSaved(boolean hides) {
        final Data current = data();
        current.shownInSaved = !hides;
        prefs().edit().putBoolean(KEY_SHOWN_IN_SAVED + current.userId, !hides).apply();
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.savedMessagesDialogsUpdate);
    }

    /** Also covers pushes about secret messages that don't say which chat they are from. */
    public boolean isSilent(long dialogId) {
        return isHidden(dialogId)
                || dialogId == NotificationsController.globalSecretChatId && !data().secretChats.isEmpty();
    }

    /** Calls ring only while the folder is open. */
    public boolean ignoresCallsFrom(long dialogId) {
        return isHidden(dialogId) && !isInOpenFolder(dialogId);
    }

    public boolean isInOpenFolder(long dialogId) {
        final String folderId = session.openFolderId();
        if (folderId == null) {
            return false;
        }
        final Data current = data();
        return contains(current, current.store.peers(folderId), dialogId);
    }

    public boolean isOpen() {
        return session.openFolderId() != null;
    }

    private boolean contains(Data current, Set<Long> peers, long dialogId) {
        if (peers.isEmpty()) {
            return false;
        }
        if (DialogObject.isEncryptedDialog(dialogId)) {
            final long userId = secretChatUser(current, DialogObject.getEncryptedChatId(dialogId));
            return userId != 0 && peers.contains(userId);
        }
        if (peers.contains(dialogId)) {
            return true;
        }
        if (DialogObject.isChatDialog(dialogId)) {
            // The old group is still around after an upgrade, but the folder has only the new one
            final TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            return chat != null && chat.migrated_to != null && peers.contains(-chat.migrated_to.channel_id);
        }
        return false;
    }

    private long secretChatUser(Data current, int secretChatId) {
        final Long userId = current.secretChats.get(secretChatId);
        if (userId != null) {
            return userId;
        }
        final TLRPC.EncryptedChat chat = MessagesController.getInstance(account).getEncryptedChat(secretChatId);
        return chat == null ? 0 : chat.user_id;
    }

    /** The one place that decides what can be put into a private folder. */
    public static boolean canHide(int account, long dialogId) {
        return (DialogObject.isUserDialog(dialogId) || DialogObject.isChatDialog(dialogId))
                && dialogId != UserConfig.getInstance(account).getClientUserId()
                && dialogId != SERVICE_NOTIFICATIONS
                && dialogId != UserObject.VERIFY
                && !ChatObject.isCommunity(account, dialogId);
    }

    /** Also true for chats of other private folders: a chat can be in several. */
    public boolean canAdd(long dialogId) {
        return isOpen() && canHide(account, dialogId) && !isInOpenFolder(dialogId);
    }

    public static boolean canBeOldPhrase(String phrase) {
        return PhraseKey.canBeOldPhrase(phrase);
    }

    /** The same list when nothing in it is hidden, a filtered copy otherwise. */
    public <T> ArrayList<T> visible(ArrayList<T> items, ToLongFunction<T> dialogId) {
        return isActive() ? without(items, dialogId, this::isHidden) : items;
    }

    public static <T> ArrayList<T> without(ArrayList<T> items, ToLongFunction<T> dialogId, LongPredicate hidden) {
        ArrayList<T> result = null;
        for (int i = 0, size = items.size(); i < size; i++) {
            final T item = items.get(i);
            if (hidden.test(dialogId.applyAsLong(item))) {
                if (result == null) {
                    result = new ArrayList<>(items.subList(0, i));
                }
            } else if (result != null) {
                result.add(item);
            }
        }
        return result == null ? items : result;
    }

    /** Adds the pinned chats that a list doesn't show: the server unpins what is missing from the order. */
    public static ArrayList<Long> keepHidden(ArrayList<Long> order, ArrayList<Long> before, LongPredicate hidden) {
        final ArrayList<Long> result = new ArrayList<>(order);
        for (Long dialogId : before) {
            if (hidden.test(dialogId) && !result.contains(dialogId)) {
                result.add(dialogId);
            }
        }
        return result;
    }

    static Set<Long> minus(Set<Long> from, Set<Long> what) {
        final Set<Long> result = new HashSet<>(from);
        result.removeAll(what);
        return result;
    }

    /** Opens a folder without a phrase. False if it has one now, or is gone. */
    public boolean open(PrivateFolder folder) {
        final PrivateFolder current = data().store.folder(folder.id);
        if (current == null || current.hasPhrase()) {
            return false;
        }
        open(current.id);
        return true;
    }

    /** Opens the folder if this is its phrase. Checks in the background and answers on the UI thread. */
    public void unlock(PrivateFolder folder, String phrase, Consumer<Boolean> done) {
        final Data current = data();
        final int before = closings;
        onPhraseQueue(() -> current.store.checkPhrase(folder.id, phrase), right -> {
            if (right) {
                openChecked(current, folder.id, before);
            }
            done.accept(right);
        });
    }

    /**
     * Opens the folder without an ID that has this phrase. Checks in the background and
     * answers on the UI thread. A newer call replaces one that hasn't started yet, which
     * then gets no answer.
     */
    public void unlockOld(String phrase, Consumer<Boolean> done) {
        final Data current = data();
        final int before = closings;
        if (pendingUnlock != null) {
            phraseQueue().cancelRunnable(pendingUnlock);
        }
        pendingUnlock = onPhraseQueue(() -> current.store.unlockOld(phrase), folderId -> {
            if (folderId != null) {
                openChecked(current, folderId, before);
            }
            done.accept(folderId != null);
        });
    }

    /** Creates a folder and opens it. False when the ID is taken. */
    public void add(String id, Consumer<Boolean> done) {
        final Data current = data();
        final int before = closings;
        onPhraseQueue(() -> current.store.add(id), folderId -> {
            if (folderId != null) {
                openChecked(current, folderId, before);
            }
            done.accept(folderId != null);
        });
    }

    /** The account or the folder may have gone during the check, or the screen may have been turned off. */
    private void openChecked(Data checked, String folderId, int before) {
        if (checked == data && checked.store.folder(folderId) != null && before == closings) {
            open(folderId);
        }
    }

    /** Of the open folder. False when the ID is taken or the folder has closed. */
    public void setId(String id, Consumer<Boolean> done) {
        final Data current = data();
        final String folderId = session.openFolderId();
        onPhraseQueue(() -> current.store.setHandle(folderId, id), done);
    }

    /** Of the open folder. A blank name removes it. */
    public void setName(String name) {
        data().store.setName(session.openFolderId(), name);
    }

    /** Of the open folder. */
    public void setListed(boolean listed) {
        data().store.setListed(session.openFolderId(), listed);
    }

    /** Of the open folder. False when it has closed or has no ID. */
    public void setPhrase(String phrase, Consumer<Boolean> done) {
        final Data current = data();
        final String folderId = session.openFolderId();
        onPhraseQueue(() -> current.store.setPhrase(folderId, phrase), done);
    }

    /** Of the open folder. False when it has closed or has no ID. */
    public boolean removePhrase() {
        return data().store.removePhrase(session.openFolderId());
    }

    /** Deletes the open folder; its chats return to the usual lists. */
    public void deleteFolder() {
        final String folderId = session.openFolderId();
        if (folderId == null) {
            return;
        }
        final PrivateFolderStore store = data().store;
        final Set<Long> peers = store.peers(folderId);
        store.delete(folderId);
        removeStubs(peers);
        close();
    }

    /** Hides these chats in the open folder. */
    public void addChats(Collection<Long> dialogIds) {
        final String folderId = session.openFolderId();
        if (folderId == null) {
            return;
        }
        final ArrayList<Long> peers = new ArrayList<>();
        for (Long dialogId : dialogIds) {
            if (canHide(account, dialogId)) {
                peers.add(dialogId);
            }
        }
        data().store.addPeers(folderId, peers);
    }

    /** Takes chats out of the open folder. A secret chat takes its user along. */
    public void removeChats(Collection<Long> dialogIds) {
        final String folderId = session.openFolderId();
        if (folderId == null) {
            return;
        }
        final Data current = data();
        final Set<Long> peers = new LinkedHashSet<>();
        for (Long dialogId : dialogIds) {
            peers.add(DialogObject.isEncryptedDialog(dialogId)
                    ? secretChatUser(current, DialogObject.getEncryptedChatId(dialogId)) : dialogId);
        }
        current.store.removePeers(folderId, peers);
        removeStubs(peers);
    }

    private void open(String folderId) {
        if (openInstance != null) {
            openInstance.close();
        }
        session.open(folderId);
        openInstance = this;
        checkIdle();
        PrivateScreens.updateSecureFlag();
        updateLists();
        loadMissingDialogs();
        closeWithoutScreens();
    }

    public void close() {
        if (!isOpen()) {
            return;
        }
        session.close();
        openInstance = null;
        AndroidUtilities.cancelRunOnUIThread(idleCheck);
        PrivateScreens.close(account);
        PrivateScreens.updateSecureFlag();
        updateLists();
    }

    public static boolean isAnyOpen() {
        return openInstance != null;
    }

    public static void closeOpenFolder() {
        closings++;
        if (openInstance != null) {
            openInstance.close();
        }
    }

    /** Has to be called for every touch and key: without them the folder closes after a while. */
    public static void onUserActivity() {
        if (openInstance != null) {
            openInstance.session.touch();
        }
    }

    /** Delayed checks don't run while the phone sleeps, so coming back to the app has to call this. */
    public static void checkIdle() {
        AndroidUtilities.cancelRunOnUIThread(idleCheck);
        if (openInstance == null) {
            return;
        }
        final long timeLeft = openInstance.session.idleTimeLeft(PrivateScreens.isBusy(openInstance.account));
        if (timeLeft == 0) {
            openInstance.close();
        } else {
            AndroidUtilities.runOnUIThread(idleCheck, Math.min(timeLeft, IDLE_CHECK_INTERVAL_MS));
        }
    }

    public void screenCreated() {
        screens++;
    }

    public void screenDestroyed() {
        screens--;
        closeWithoutScreens();
    }

    /** Posted, since one screen may be replacing another, and closing changes the screens too. */
    private void closeWithoutScreens() {
        AndroidUtilities.runOnUIThread(() -> {
            if (screens == 0) {
                close();
            }
        });
    }

    /** Has to run before the account forgets its user id. */
    public void onLogout() {
        close();
        Data current = data();
        if (current == EMPTY) {
            current = data;
        }
        if (current == null) {
            return;
        }
        current.store.clear();
        prefs().edit().remove(KEY_SECRET_CHATS + current.userId).remove(KEY_SHOWN_IN_SAVED + current.userId).apply();
        data = null;
    }

    public void onGroupUpgraded(long from, long to) {
        final PrivateFolderStore store = data().store;
        if (store.hiddenPeers().contains(from)) {
            store.replacePeer(from, to);
        }
    }

    public void onSecretChat(int secretChatId, long userId) {
        final Data current = data();
        if (!current.store.hiddenPeers().contains(userId) || current.secretChats.containsKey(secretChatId)) {
            return;
        }
        addSecretChats(current, Collections.singletonMap(secretChatId, userId));
    }

    // Any thread, sometimes in the middle of a loop over the chat list, so everything is posted
    void onHiddenChatsChanged() {
        final Data current = data;
        AndroidUtilities.runOnUIThread(() -> {
            if (current == null || current != data()) {
                return;
            }
            updateLists();
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.savedMessagesDialogsUpdate);
            final MessagesStorage storage = MessagesStorage.getInstance(account);
            storage.getStorageQueue().postRunnable(() -> {
                addSecretChats(current, findSecretChats(storage, current));
                storage.resetAllUnreadCounters(false);
                AndroidUtilities.runOnUIThread(() -> {
                    loadMissingDialogs();
                    updateOtherLists(current);
                });
            });
        });
    }

    private void updateOtherLists(Data current) {
        if (current != data) {
            return;
        }
        final Set<Long> dialogs = current.hiddenDialogs();
        final Set<Long> hidden = minus(dialogs, current.appliedDialogs);
        final boolean returned = !dialogs.containsAll(current.appliedDialogs);
        current.appliedDialogs = dialogs;
        if (hidden.isEmpty() && !returned) {
            return;
        }
        final NotificationsController controller = NotificationsController.getInstance(account);
        final MediaDataController mediaData = MediaDataController.getInstance(account);
        for (Long dialogId : hidden) {
            controller.removeNotificationsForDialog(dialogId);
            controller.processReadStories(dialogId, 0);
            // System settings list these channels by the name of the chat
            controller.deleteNotificationChannel(dialogId, 0);
            mediaData.uninstallShortcut(dialogId, MediaDataController.SHORTCUT_TYPE_USER_OR_CHAT);
        }
        ContactsController.getInstance(account).updateVisibleContacts();
        updateWidgets();
        if (account == UserConfig.selectedAccount) {
            // The launcher menu belongs to the current account
            mediaData.buildShortcuts();
        }
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.reloadHints);
        // Birthdays in the hint above the chat list
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.premiumPromoUpdated);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.storiesUpdated);
        if (returned) {
            // Their unread messages were left out when the notifications were loaded
            MessagesStorage.getInstance(account).loadUnreadMessages();
        }
        controller.updateBadge();
    }

    private static void updateWidgets() {
        final Context context = ApplicationLoader.applicationContext;
        final AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) {
            return;
        }
        for (int id : manager.getAppWidgetIds(new ComponentName(context, ChatsWidgetProvider.class))) {
            ChatsWidgetProvider.updateWidget(context, manager, id);
        }
        for (int id : manager.getAppWidgetIds(new ComponentName(context, ContactsWidgetProvider.class))) {
            ContactsWidgetProvider.updateWidget(context, manager, id);
        }
        for (int id : manager.getAppWidgetIds(new ComponentName(context, FeedWidgetProvider.class))) {
            manager.notifyAppWidgetViewDataChanged(id, R.id.list_view);
        }
    }

    private void updateLists() {
        MessagesController.getInstance(account).sortDialogs(null);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
    }

    /** Chats of the open folder can be older than the loaded part of the chat list. */
    private void loadMissingDialogs() {
        final String folderId = session.openFolderId();
        if (folderId == null) {
            return;
        }
        final MessagesController controller = MessagesController.getInstance(account);
        final Data current = data();
        final ArrayList<Long> missing = new ArrayList<>();
        final ArrayList<Long> users = new ArrayList<>();
        final ArrayList<Long> chats = new ArrayList<>();
        final Set<Long> peers = current.store.peers(folderId);
        for (Long peer : peers) {
            if (controller.dialogs_dict.get(peer) == null) {
                missing.add(peer);
                if (peer > 0) {
                    users.add(peer);
                } else {
                    chats.add(-peer);
                }
            }
        }
        for (Map.Entry<Integer, Long> secretChat : current.secretChats.entrySet()) {
            final long dialogId = DialogObject.makeEncryptedDialogId(secretChat.getKey());
            if (peers.contains(secretChat.getValue()) && controller.dialogs_dict.get(dialogId) == null) {
                missing.add(dialogId);
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            final ArrayList<TLRPC.User> loadedUsers = new ArrayList<>();
            final ArrayList<TLRPC.Chat> loadedChats = new ArrayList<>();
            try {
                if (!users.isEmpty()) {
                    storage.getUsersInternal(users, loadedUsers);
                }
                if (!chats.isEmpty()) {
                    storage.getChatsInternal(TextUtils.join(",", chats), loadedChats);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            AndroidUtilities.runOnUIThread(() -> {
                controller.putUsers(loadedUsers, true);
                controller.putChats(loadedChats, true);
                for (Long dialogId : missing) {
                    // The folder may have closed, or lost the chat, in the meantime
                    if (isInOpenFolder(dialogId)) {
                        controller.loadPrivateDialog(dialogId);
                    }
                }
            });
        });
    }

    /** Outside the folder a dialog without messages would look like a chat that never was there. */
    private void removeStubs(Collection<Long> peers) {
        final MessagesController controller = MessagesController.getInstance(account);
        for (Long peer : peers) {
            final TLRPC.Dialog dialog = controller.dialogs_dict.get(peer);
            if (dialog != null && dialog.top_message == 0 && dialog.last_message_date == 0
                    && MediaDataController.getInstance(account).getDraft(peer, 0) == null) {
                controller.removeDraftDialogIfNeed(peer);
            }
        }
    }

    private static Map<Integer, Long> findSecretChats(MessagesStorage storage, Data current) {
        final ArrayList<Long> users = new ArrayList<>();
        for (Long peer : current.store.hiddenPeers()) {
            if (peer > 0) {
                users.add(peer);
            }
        }
        final Map<Integer, Long> found = new HashMap<>();
        if (users.isEmpty()) {
            return found;
        }
        SQLiteCursor cursor = null;
        try {
            cursor = storage.getDatabase().queryFinalized("SELECT uid, user FROM enc_chats WHERE user IN(" + TextUtils.join(",", users) + ")");
            while (cursor.next()) {
                found.put(cursor.intValue(0), cursor.longValue(1));
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
        return found;
    }

    /** Also forgets the secret chats of users who are no longer hidden. */
    private void addSecretChats(Data current, Map<Integer, Long> found) {
        synchronized (this) {
            if (current != data) {
                return;
            }
            final Map<Integer, Long> updated = new HashMap<>(current.secretChats);
            updated.putAll(found);
            updated.values().retainAll(current.store.hiddenPeers());
            if (updated.equals(current.secretChats)) {
                return;
            }
            current.secretChats = Collections.unmodifiableMap(updated);
            final JsonObject json = new JsonObject();
            for (Map.Entry<Integer, Long> secretChat : updated.entrySet()) {
                json.addProperty(String.valueOf(secretChat.getKey()), secretChat.getValue());
            }
            prefs().edit().putString(KEY_SECRET_CHATS + current.userId, json.toString()).apply();
        }
    }

    private static Map<Integer, Long> readSecretChats(long userId) {
        final Map<Integer, Long> result = new HashMap<>();
        final String json = prefs().getString(KEY_SECRET_CHATS + userId, null);
        if (json != null) {
            try {
                for (Map.Entry<String, JsonElement> entry : JsonParser.parseString(json).getAsJsonObject().entrySet()) {
                    result.put(Integer.parseInt(entry.getKey()), entry.getValue().getAsLong());
                }
            } catch (RuntimeException e) {
                FileLog.e(e);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static DispatchQueue phraseQueue() {
        if (phraseQueue == null) {
            phraseQueue = new DispatchQueue("privateChatsQueue");
        }
        return phraseQueue;
    }

    private static <T> Runnable onPhraseQueue(Supplier<T> work, Consumer<T> done) {
        final Runnable runnable = () -> {
            final T result = work.get();
            AndroidUtilities.runOnUIThread(() -> done.accept(result));
        };
        phraseQueue().postRunnable(runnable);
        return runnable;
    }
}
