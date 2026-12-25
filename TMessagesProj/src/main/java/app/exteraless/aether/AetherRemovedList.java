package app.exteraless.aether;

import android.net.Uri;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

import app.exteraless.privatechats.PrivateChats;

/** What the person removed from mauve on this phone, and what can be done about it. */
public final class AetherRemovedList {

    private static final int MAX_FILE_SIZE = 5 * 1024 * 1024;

    /** The biggest number first. Without the chats of a closed private folder, like the total. */
    public final List<AetherRemovedChats.Chat> chats;
    public final int total;
    /** Whether an export has anything in it, shown here or not. */
    public final boolean hasRecords;

    /** False when the cache couldn't be read, as on a full disk. There are no chats and no total then. */
    public final boolean isCounted;

    private AetherRemovedList(List<AetherRemovedChats.Chat> chats, boolean hasRecords, boolean isCounted) {
        this.chats = chats;
        this.isCounted = isCounted;
        this.total = AetherRemovedChats.total(chats);
        this.hasRecords = hasRecords;
    }

    /** What came of a file. */
    public static final class Imported {

        public enum Kind { MERGED, NOTHING_NEW, NOT_A_LIST, ANOTHER_ACCOUNT, NEWER, UNREADABLE }

        public final Kind kind;
        /** How many records changed. */
        public final int changes;
        /** The chats in the file. */
        final Set<Long> peers;

        private Imported(Kind kind, int changes, Set<Long> peers) {
            this.kind = kind;
            this.changes = changes;
            this.peers = peers;
        }

        private static Imported failed(Kind kind) {
            return new Imported(kind, 0, Collections.emptySet());
        }
    }

    static AetherRemovedList of(AetherCache cache, AetherRemoved removed, long userId, LongPredicate isHidden) {
        boolean hasRecords = removed.hasRecords(userId);
        try {
            return new AetherRemovedList(AetherRemovedChats.list(cache, removed, userId, isHidden), hasRecords, true);
        } catch (RuntimeException e) {
            logFailure("removed messages weren't counted", e);
            return new AetherRemovedList(Collections.emptyList(), hasRecords, false);
        }
    }

    /** @param done on the UI thread. The people of the chats are in {@link MessagesController} then, if they are known at all */
    public static void load(int account, Utilities.Callback<AetherRemovedList> done) {
        long userId = userId(account);
        Utilities.globalQueue.postRunnable(() -> {
            PrivateChats privateChats = PrivateChats.getInstance(account);
            AetherRemovedList list = RoomAetherCache.exists()
                    ? of(RoomAetherCache.get(), AetherRemoved.get(), userId, peer -> privateChats.isHidden(peer) && !privateChats.isInOpenFolder(peer))
                    : new AetherRemovedList(Collections.emptyList(), AetherRemoved.get().hasRecords(userId), true);
            ArrayList<Long> missing = new ArrayList<>();
            for (AetherRemovedChats.Chat chat : list.chats) {
                if (MessagesController.getInstance(account).getUser(chat.peer) == null) {
                    missing.add(chat.peer);
                }
            }
            MessagesStorage storage = MessagesStorage.getInstance(account);
            storage.getStorageQueue().postRunnable(() -> {
                ArrayList<TLRPC.User> users = missing.isEmpty() ? new ArrayList<>() : storage.getUsers(missing);
                AndroidUtilities.runOnUIThread(() -> {
                    if (userId(account) == userId) {
                        MessagesController.getInstance(account).putUsers(users, true);
                    }
                    done.run(list);
                });
            });
        });
    }

    /** UI thread, like the rest. The messages return to an open chat at once. */
    public static void restore(int account, long peer) {
        AetherRemoved.get().restore(userId(account), peer);
        AetherChats.onRemovedChanged(account, Collections.singleton(peer));
    }

    /** The chats of a closed private folder too. */
    public static void restoreAll(int account) {
        AetherChats.onRemovedChanged(account, AetherRemoved.get().restoreAll(userId(account)));
    }

    /** @param done on the UI thread, gets null when the file couldn't be written */
    public static void exportFile(int account, Utilities.Callback<File> done) {
        long userId = userId(account);
        Utilities.globalQueue.postRunnable(() -> {
            File file = new File(AndroidUtilities.getCacheDir(), fileName(LocalDate.now()));
            boolean written = false;
            try {
                Files.write(file.toPath(), AetherRemoved.get().export(userId).getBytes(StandardCharsets.UTF_8));
                written = true;
            } catch (IOException | RuntimeException e) {
                logFailure("the list of removed messages wasn't written", e);
            }
            File result = written ? file : null;
            AndroidUtilities.runOnUIThread(() -> done.run(result));
        });
    }

    /** @param done on the UI thread */
    public static void importFile(int account, Uri uri, Utilities.Callback<Imported> done) {
        long userId = userId(account);
        Utilities.globalQueue.postRunnable(() -> {
            AetherRemovedFile.Parsed parsed = null;
            try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                parsed = parse(userId, readText(in, MAX_FILE_SIZE));
            } catch (IOException | RuntimeException e) {
                logFailure("a list of removed messages wasn't read", e);
            }
            AetherRemovedFile.Parsed list = parsed;
            AndroidUtilities.runOnUIThread(() -> {
                // Logging out runs on this thread too, so it can't come in between
                Imported result = merge(AetherRemoved.get(), userId, userId(account), list);
                if (result.kind == Imported.Kind.MERGED) {
                    AetherChats.onRemovedChanged(account, result.peers);
                }
                done.run(result);
            });
        });
    }

    /** @param text null for a file that is too long to be a list */
    static AetherRemovedFile.Parsed parse(long userId, String text) {
        return AetherRemovedFile.read(userId, text != null ? text : "");
    }

    /**
     * @param currentUserId who is logged in by now
     * @param parsed        null for a file that couldn't be read
     */
    static Imported merge(AetherRemoved removed, long userId, long currentUserId, AetherRemovedFile.Parsed parsed) {
        if (parsed == null || currentUserId != userId) {
            return Imported.failed(Imported.Kind.UNREADABLE);
        }
        switch (parsed.problem) {
            case NOT_A_LIST:
                return Imported.failed(Imported.Kind.NOT_A_LIST);
            case ANOTHER_ACCOUNT:
                return Imported.failed(Imported.Kind.ANOTHER_ACCOUNT);
            case NEWER:
                return Imported.failed(Imported.Kind.NEWER);
        }
        int changes = removed.merge(userId, parsed);
        if (changes == 0) {
            return Imported.failed(Imported.Kind.NOTHING_NEW);
        }
        Set<Long> peers = new HashSet<>();
        parsed.messages.forEach(message -> peers.add(message.peer));
        parsed.ranges.forEach(range -> peers.add(range.peer));
        return new Imported(Imported.Kind.MERGED, changes, peers);
    }

    /** Null when there are more bytes than the limit. */
    static String readText(InputStream in, int limit) throws IOException {
        if (in == null) {
            throw new IOException("no file");
        }
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (text.size() + read > limit) {
                return null;
            }
            text.write(buffer, 0, read);
        }
        return new String(text.toByteArray(), StandardCharsets.UTF_8);
    }

    static String fileName(LocalDate day) {
        return "mauve-removed-messages-" + day + ".json";
    }

    // Only the type: the text may name the row or the file
    private static void logFailure(String what, Exception e) {
        FileLog.e("aether: " + what + ": " + e.getClass().getSimpleName());
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }
}
