package app.exteraless.aether;

import com.google.gson.JsonParser;

/** Answers about an account with the limits a test needs. */
final class TestOverview {

    private TestOverview() {
    }

    /** @param limits objects of the contract, separated by commas */
    static AetherOverview withLimits(String limits) {
        return AetherOverview.parse(JsonParser.parseString("{\"plan\":{\"tier\":\"pro\",\"name\":\"Pro\",\"until\":1771027200},"
                + "\"balance_cents\":420,\"member_since\":1787961600,"
                + "\"archive\":{\"messages\":48216,\"chats\":37,\"vault_entries\":12},"
                + "\"limits\":[" + limits + "],"
                + "\"referral\":{\"invited\":3,\"earned_cents\":110,\"percent\":8},"
                + "\"links\":{\"store\":\"https://t.me/aetherBot?start=store\"}}").getAsJsonObject());
    }

    static String limit(String key, long limit, long used) {
        return "{\"key\":\"" + key + "\",\"limit\":" + limit + ",\"used\":" + used + "}";
    }

    static String limit(String key, long limit) {
        return "{\"key\":\"" + key + "\",\"limit\":" + limit + "}";
    }
}
