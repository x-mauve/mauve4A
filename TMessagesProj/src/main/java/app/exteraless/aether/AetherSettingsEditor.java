package app.exteraless.aether;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;

/** Changes the bot's settings one at a time and never shows more than the server confirmed. UI thread. */
public final class AetherSettingsEditor {

    /** Blocks. */
    interface Server {
        AetherApi.Result<AetherSettings> load();

        AetherApi.Result<AetherSettings> change(String field, Object value);
    }

    public interface Listener {
        /** The settings are other ones now, or a field has started or stopped changing. */
        void onChanged();

        /** A change was refused, or the first settings didn't come. */
        void onError(AetherError error);
    }

    private final Server server;
    private final Executor background;
    private final Executor ui;
    private final Listener listener;

    private AetherSettings settings;
    /** The last value that waits for each field, in the order of the first taps. */
    private final Map<String, Object> waiting = new LinkedHashMap<>();
    /** The field whose change is on its way, null for none. */
    private String sending;
    private boolean loading;
    private boolean loadWanted;

    AetherSettingsEditor(Server server, Executor background, Executor ui, Listener listener) {
        this.server = server;
        this.background = background;
        this.ui = ui;
        this.listener = listener;
    }

    /** Does nothing while the settings are already on their way. */
    public void load() {
        if (!loading) {
            loadWanted = true;
            next();
        }
    }

    /** What the server said last, null before that. */
    public AetherSettings settings() {
        return settings;
    }

    /** @param value a String, a Boolean or a Number. Replaces the one that still waits for this field */
    public void change(String field, Object value) {
        waiting.put(field, value);
        next();
        listener.onChanged();
    }

    public boolean isChanging(String field) {
        return field.equals(sending) || waiting.containsKey(field);
    }

    private void next() {
        if (loading || sending != null) {
            return;
        }
        if (loadWanted) {
            loadWanted = false;
            loading = true;
            background.execute(() -> {
                AetherApi.Result<AetherSettings> answer = server.load();
                ui.execute(() -> onLoaded(answer));
            });
        } else if (!waiting.isEmpty()) {
            Iterator<Map.Entry<String, Object>> first = waiting.entrySet().iterator();
            Map.Entry<String, Object> change = first.next();
            String field = sending = change.getKey();
            Object value = change.getValue();
            first.remove();
            background.execute(() -> {
                AetherApi.Result<AetherSettings> answer = server.change(field, value);
                ui.execute(() -> onAnswer(answer));
            });
        }
    }

    private void onLoaded(AetherApi.Result<AetherSettings> answer) {
        loading = false;
        if (answer.isSuccessful()) {
            settings = answer.value;
        }
        next();
        if (answer.isSuccessful()) {
            listener.onChanged();
        } else if (settings == null) {
            listener.onError(answer.error);
        }
    }

    private void onAnswer(AetherApi.Result<AetherSettings> answer) {
        sending = null;
        if (answer.isSuccessful()) {
            settings = answer.value;
        } else {
            // They would most likely fail the same way, each with a message of its own
            waiting.clear();
            // The plan may have ended since the settings came: what it locks now has to show
            loadWanted |= answer.error.kind == AetherError.Kind.PLAN_REQUIRED;
        }
        next();
        listener.onChanged();
        if (!answer.isSuccessful()) {
            listener.onError(answer.error);
        }
    }
}
