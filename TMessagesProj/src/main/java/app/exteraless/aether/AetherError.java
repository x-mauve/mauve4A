package app.exteraless.aether;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Why Aether didn't do what it was asked. */
public final class AetherError {

    public enum Kind {
        /** Nothing arrived, or it can't be trusted. */
        NETWORK,
        /** The key of this phone is there but can't sign. Connecting again makes a new one. */
        KEY,
        BAD_REQUEST,
        UNKNOWN_DEVICE,
        BAD_SIGNATURE,
        DEVICE_STATE,
        PLAN_REQUIRED,
        NOT_FOUND,
        /** The server retired this version of the API. */
        UPDATE_REQUIRED,
        RATE_LIMITED,
        SERVER
    }

    public final Kind kind;
    /** Null when the error has none, like the next two. */
    public final String state;
    public final String link;
    public final String tier;
    /** 0 when the error has none. */
    public final int retryAfterSeconds;

    private AetherError(Kind kind, JsonObject details) {
        this.kind = kind;
        this.state = string(details, "state");
        this.link = string(details, "link");
        this.tier = string(details, "tier");
        this.retryAfterSeconds = seconds(details, "retry_after");
    }

    static AetherError of(AetherHttp.Answer answer) {
        return new AetherError(kind(answer.code), answer.error);
    }

    /** The server answered, but not with what the contract promises. */
    static AetherError broken() {
        return new AetherError(Kind.SERVER, null);
    }

    private static Kind kind(String code) {
        switch (code) {
            case AetherHttp.NETWORK:
                return Kind.NETWORK;
            case AetherHttp.KEY:
                return Kind.KEY;
            case "bad_request":
            case "method_not_allowed":
            case "too_large":
                return Kind.BAD_REQUEST;
            case "unknown_device":
                return Kind.UNKNOWN_DEVICE;
            case "unsigned":
            case "bad_signature":
            case "replayed":
            case "clock_skew":
                return Kind.BAD_SIGNATURE;
            case "device_state":
                return Kind.DEVICE_STATE;
            case "plan_required":
                return Kind.PLAN_REQUIRED;
            case "not_found":
                return Kind.NOT_FOUND;
            case "update_required":
                return Kind.UPDATE_REQUIRED;
            case "rate_limited":
                return Kind.RATE_LIMITED;
            default:
                return Kind.SERVER;
        }
    }

    // Forgiving, unlike AetherJson: the kind still counts when a detail is broken

    private static String string(JsonObject details, String name) {
        JsonElement value = details != null ? details.get(name) : null;
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static int seconds(JsonObject details, String name) {
        JsonElement value = details != null ? details.get(name) : null;
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return 0;
        }
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value.getAsLong()));
    }
}
