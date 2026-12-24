package app.exteraless.aether;

import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * What messages said before they were edited. Kept in memory only: how many versions a person may
 * see depends on the plan.
 */
final class AetherHistory {

    interface Server {
        /** Blocks. */
        AetherApi.Result<AetherApi.History> load(long userId, long peer, int messageId);
    }

    /** Messages in memory. */
    static final int KEPT = 50;

    private static final class Kept {
        final int editDate;
        final AetherApi.History history;

        Kept(int editDate, AetherApi.History history) {
            this.editDate = editDate;
            this.history = history;
        }
    }

    private static final class Request {
        final long userId;
        boolean loggedOut;
        boolean cancelled;

        Request(long userId) {
            this.userId = userId;
        }
    }

    private final Server server;
    private final Executor background;
    private final Executor ui;
    /** By user, peer and message, the one read last at the end. */
    private final Map<String, Kept> kept = new LinkedHashMap<>(16, 0.75f, true);
    private final List<Request> running = new ArrayList<>();

    AetherHistory(Server server, Executor background, Executor ui) {
        this.server = server;
        this.background = background;
        this.ui = ui;
    }

    /**
     * Call on the UI thread.
     *
     * @param editDate another edit makes the copy in memory old
     * @param done     called at once when the history is in memory
     * @return cancels it: done isn't called then
     */
    Runnable load(long userId, long peer, int messageId, int editDate, Utilities.Callback<AetherApi.Result<AetherApi.History>> done) {
        String key = userId + ":" + peer + ":" + messageId;
        Request request = new Request(userId);
        Kept copy;
        synchronized (this) {
            copy = kept.get(key);
            if (copy == null || copy.editDate != editDate) {
                copy = null;
                running.add(request);
            }
        }
        if (copy != null) {
            done.run(AetherApi.Result.success(copy.history));
            return () -> {
            };
        }
        background.execute(() -> {
            AetherApi.Result<AetherApi.History> result = server.load(userId, peer, messageId);
            ui.execute(() -> {
                boolean silent;
                synchronized (this) {
                    running.remove(request);
                    silent = request.loggedOut || request.cancelled;
                    if (!request.loggedOut && result.isSuccessful() && isFinal(result.value, editDate)) {
                        keep(key, new Kept(editDate, result.value));
                    }
                }
                if (!silent) {
                    done.run(result);
                }
            });
        });
        return () -> {
            synchronized (this) {
                request.cancelled = true;
            }
        };
    }

    /** Whether asking again would bring the same. */
    private static boolean isFinal(AetherApi.History history, int editDate) {
        if (history.truncated) {
            // With a higher plan there is more of it
            return false;
        }
        for (AetherMessage.Version version : history.versions) {
            if (!version.current) {
                // The newest earlier one ended with the last edit, or Aether hasn't heard of that edit yet
                return version.editedAt >= editDate;
            }
        }
        return false;
    }

    private void keep(String key, Kept copy) {
        kept.put(key, copy);
        if (kept.size() > KEPT) {
            Iterator<String> oldest = kept.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }

    synchronized void onLogout(long userId) {
        kept.keySet().removeIf(key -> key.startsWith(userId + ":"));
        for (Request request : running) {
            request.loggedOut |= request.userId == userId;
        }
    }

    /**
     * Whether the menu of a message offers it.
     *
     * @param live       Aether archives the chat right now
     * @param hasHistory what is known about a deleted message, no matter for the others
     * @param editHidden Telegram doesn't show the edit, as when only the reactions have changed
     */
    static boolean isOffered(boolean live, boolean deleted, boolean hasHistory, int editDate, boolean editHidden) {
        return live && (deleted ? hasHistory : editDate != 0 && !editHidden);
    }
}
