package app.exteraless.orbit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.telegram.messenger.FileLog;

import java.util.List;

/** {@code POST /v1/lookup}: everything Orbit shows about the users on the screen. */
public final class OrbitLookup {

    private OrbitLookup() {
    }

    /**
     * Returns the found users keyed by ID, or null when the lookup failed. Blocks.
     * It carries no token on purpose: Orbit must not learn who looks at whom.
     */
    public static JsonObject load(List<Long> ids) {
        OrbitHttp.Response response = send(Orbit.http(), ids);
        if (!response.isSuccessful() || response.body == null) {
            FileLog.e("orbit: lookup failed: " + response);
            return null;
        }
        return OrbitConfig.object(response.body, "users");
    }

    static OrbitHttp.Response send(OrbitHttp http, List<Long> ids) {
        JsonArray array = new JsonArray();
        for (Long id : ids) {
            array.add(id);
        }
        JsonObject body = new JsonObject();
        body.add("ids", array);
        return http.send(http.request("/v1/lookup").post(OrbitHttp.body(body)).build(), OrbitHttp.Retry.BACKGROUND);
    }

    /** The mark is an object without fields so far, its presence is what counts. */
    public static boolean isClient(JsonObject user) {
        return user.get("client") instanceof JsonObject;
    }

    public static long badgeEmojiId(JsonObject user) {
        return OrbitConfig.number(OrbitConfig.object(user, "badge"), "emoji_id", 0);
    }

    public static String badgeDescription(JsonObject user) {
        String description = OrbitConfig.string(OrbitConfig.object(user, "badge"), "description");
        return description != null ? description : "";
    }
}
