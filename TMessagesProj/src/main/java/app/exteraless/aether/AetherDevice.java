package app.exteraless.aether;

import com.google.gson.JsonObject;

/** A phone connected to the Aether account. */
public final class AetherDevice {

    public final String id;
    public final String name;
    public final String clientVersion;
    /** Which Telegram session it is; empty when the phone didn't know. */
    public final String sessionRef;
    public final long createdAt;
    public final long seenAt;
    /** This phone. */
    public final boolean current;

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
