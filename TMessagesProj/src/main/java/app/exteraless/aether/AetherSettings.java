package app.exteraless.aether;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.function.Function;

/** The bot's settings that can be changed from mauve. */
public final class AetherSettings {

    /** Names of the fields, for {@link AetherSettingsEditor#change}. */
    public static final String LANGUAGE = "language";
    public static final String RETENTION_MODE = "retention_mode";
    public static final String RETENTION_TTL_SECONDS = "retention_ttl_seconds";
    public static final String RETENTION_IN_CHAT = "retention_in_chat";
    public static final String ACTIONS_PREFIX = "actions_prefix";
    public static final String VAULT_REVEAL_TTL_SECONDS = "vault_reveal_ttl_seconds";

    public final Setting<String> language;
    public final Setting<String> retentionMode;
    public final Setting<Long> retentionTtlSeconds;
    public final Setting<Boolean> retentionInChat;
    public final Setting<String> actionsPrefix;
    public final Setting<Long> vaultRevealTtlSeconds;

    public static final class Setting<T> {
        public final T value;
        /** Empty when the server names none. */
        public final List<T> options;
        /** The plan that includes this setting; null when the current one does. */
        public final String lockedTier;

        private Setting(JsonObject json, Function<JsonElement, T> parse) {
            value = parse.apply(AetherJson.required(json, "value"));
            options = AetherJson.list(json, "options", parse);
            JsonObject locked = AetherJson.object(json, "locked");
            lockedTier = locked != null ? AetherJson.text(locked, "tier") : null;
        }
    }

    private AetherSettings(JsonObject json) {
        language = setting(json, LANGUAGE, AetherJson::string);
        retentionMode = setting(json, RETENTION_MODE, AetherJson::string);
        retentionTtlSeconds = setting(json, RETENTION_TTL_SECONDS, AetherJson::number);
        retentionInChat = setting(json, RETENTION_IN_CHAT, AetherJson::flag);
        actionsPrefix = setting(json, ACTIONS_PREFIX, AetherJson::string);
        vaultRevealTtlSeconds = setting(json, VAULT_REVEAL_TTL_SECONDS, AetherJson::number);
    }

    private static <T> Setting<T> setting(JsonObject json, String name, Function<JsonElement, T> parse) {
        return new Setting<>(AetherJson.requiredObject(json, name), parse);
    }

    static AetherSettings parse(JsonObject json) {
        return new AetherSettings(json);
    }
}
