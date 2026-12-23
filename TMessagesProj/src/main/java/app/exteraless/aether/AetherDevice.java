package app.exteraless.aether;

import com.google.gson.JsonObject;

/** A phone connected to the Aether account. */
final class AetherDevice {

    final String id;
    final String name;
    final String clientVersion;
    /** Which Telegram session it is; empty when the phone didn't know. */
    final String sessionRef;
    final long createdAt;
    final long seenAt;
    /** This phone. */
    final boolean current;

    private AetherDevice(JsonObject json) {
        id = AetherJson.string(AetherJson.required(json, "device_id"));
        name = AetherJson.text(json, "name");
        clientVersion = AetherJson.text(json, "client_version");
        sessionRef = AetherJson.text(json, "session_ref");
        createdAt = AetherJson.number(json, "created_at");
        seenAt = AetherJson.number(json, "seen_at");
        current = AetherJson.flag(json, "current");
    }

    static AetherDevice parse(JsonObject json) {
        return new AetherDevice(json);
    }
}
