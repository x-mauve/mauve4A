package app.exteraless.aether;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.function.Function;

/** The bot's settings that can be changed from mauve. */
final class AetherSettings {

    final Setting<String> language;
    final Setting<String> retentionMode;
    final Setting<Long> retentionTtlSeconds;
    final Setting<Boolean> retentionInChat;
    final Setting<String> actionsPrefix;
    final Setting<Long> vaultRevealTtlSeconds;

    static final class Setting<T> {
        final T value;
        /** Empty when the server names none. */
        final List<T> options;
        /** The plan that includes this setting; null when the current one does. */
        final String lockedTier;

        private Setting(JsonObject json, Function<JsonElement, T> parse) {
            value = parse.apply(AetherJson.required(json, "value"));
            options = AetherJson.list(json, "options", parse);
            JsonObject locked = AetherJson.object(json, "locked");
            lockedTier = locked != null ? AetherJson.text(locked, "tier") : null;
        }
    }

    private AetherSettings(JsonObject json) {
        language = setting(json, "language", AetherJson::string);
        retentionMode = setting(json, "retention_mode", AetherJson::string);
        retentionTtlSeconds = setting(json, "retention_ttl_seconds", AetherJson::number);
        retentionInChat = setting(json, "retention_in_chat", AetherJson::flag);
        actionsPrefix = setting(json, "actions_prefix", AetherJson::string);
        vaultRevealTtlSeconds = setting(json, "vault_reveal_ttl_seconds", AetherJson::number);
    }

    private static <T> Setting<T> setting(JsonObject json, String name, Function<JsonElement, T> parse) {
        return new Setting<>(AetherJson.requiredObject(json, name), parse);
    }

    static AetherSettings parse(JsonObject json) {
        return new AetherSettings(json);
    }
}
