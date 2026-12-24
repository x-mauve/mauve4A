package app.exteraless.aether;

import com.google.gson.JsonObject;

import java.util.List;

/** The phones connected to an Aether account. */
public final class AetherDevices {

    public final List<AetherDevice> list;
    /** How many the account may have. */
    public final int limit;

    private AetherDevices(List<AetherDevice> list, int limit) {
        this.list = list;
        this.limit = limit;
    }

    static AetherDevices parse(JsonObject json) {
        AetherJson.required(json, "limit");
        return new AetherDevices(AetherJson.list(json, "devices", device -> AetherDevice.parse(device.getAsJsonObject())),
                AetherJson.integer(json, "limit"));
    }
}
