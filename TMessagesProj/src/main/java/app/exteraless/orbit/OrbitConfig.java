package app.exteraless.orbit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The answer of {@code GET /v1/config}. Anything malformed or unknown in it is ignored. */
public final class OrbitConfig {

    private static final long MIN_REFRESH_SECONDS = 300;
    private static final long DEFAULT_REFRESH_SECONDS = 3600;
    private static final long MIN_LOOKUP_TTL_SECONDS = 60;
    private static final long DEFAULT_LOOKUP_TTL_SECONDS = 600;
    private static final int LOOKUP_IDS_CAP = 100;

    public static final class Version {
        public final int code;
        public final String name;

        Version(int code, String name) {
            this.code = code;
            this.name = name;
        }
    }

    private final JsonObject modules;
    private final Set<String> disabledFeatures;
    /** Null when the server sets no threshold. */
    public final Version recommended;
    public final Version minimum;
    public final String releaseUrl;
    public final long refreshIntervalSeconds;
    public final int lookupMaxIds;
    public final long lookupTtlSeconds;

    private OrbitConfig(JsonObject json, int versionCode) {
        modules = object(json, "modules");
        disabledFeatures = Collections.unmodifiableSet(disabledFeatures(object(json, "features"), versionCode));
        JsonObject versions = object(json, "client_versions");
        recommended = version(object(versions, "recommended"));
        minimum = version(object(versions, "minimum"));
        String url = string(versions, "release_url");
        releaseUrl = url != null && url.startsWith("https://") ? url : null;
        refreshIntervalSeconds = Math.max(MIN_REFRESH_SECONDS, number(json, "refresh_interval_seconds", DEFAULT_REFRESH_SECONDS));
        JsonObject lookup = object(json, "lookup");
        lookupMaxIds = (int) Math.max(1, Math.min(LOOKUP_IDS_CAP, number(lookup, "max_ids", LOOKUP_IDS_CAP)));
        lookupTtlSeconds = Math.max(MIN_LOOKUP_TTL_SECONDS, number(lookup, "cache_ttl_seconds", DEFAULT_LOOKUP_TTL_SECONDS));
    }

    static OrbitConfig parse(JsonObject json, int versionCode) {
        return new OrbitConfig(json, versionCode);
    }

    public boolean hasModule(String id) {
        return modules.get(id) instanceof JsonObject;
    }

    /** Settings of a module, empty when it is off. */
    public JsonObject module(String id) {
        return object(modules, id);
    }

    /** Switching off {@code player} switches off {@code player.online_lyrics} too. */
    boolean isFeatureOff(String id) {
        if (disabledFeatures.isEmpty()) {
            return false;
        }
        for (int end = id.length(); end > 0; end = id.lastIndexOf('.', end - 1)) {
            if (disabledFeatures.contains(id.substring(0, end))) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> disabledFeatures(JsonObject features, int versionCode) {
        HashSet<String> result = new HashSet<>();
        for (Map.Entry<String, JsonElement> entry : features.entrySet()) {
            if (!(entry.getValue() instanceof JsonObject)) {
                continue;
            }
            JsonObject rule = (JsonObject) entry.getValue();
            JsonElement enabled = rule.get("enabled");
            boolean off = enabled != null && enabled.isJsonPrimitive()
                    && enabled.getAsJsonPrimitive().isBoolean() && !enabled.getAsBoolean();
            if (off && versionCode >= number(rule, "min_version_code", Long.MIN_VALUE)
                    && versionCode <= number(rule, "max_version_code", Long.MAX_VALUE)) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    private static Version version(JsonObject json) {
        long code = number(json, "version_code", 0);
        return code > 0 && code <= Integer.MAX_VALUE ? new Version((int) code, string(json, "version_name")) : null;
    }

    static JsonObject object(JsonObject json, String key) {
        JsonElement value = json.get(key);
        return value instanceof JsonObject ? (JsonObject) value : new JsonObject();
    }

    static String string(JsonObject json, String key) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    static long number(JsonObject json, String key, long fallback) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        try {
            // Custom emoji IDs and backup revisions don't fit into a double
            return value.getAsLong();
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
