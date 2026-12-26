package app.exteraless.aether;

import com.google.gson.JsonObject;

import java.util.List;

/** The numbers of the account. */
public final class AetherOverview {

    public final Plan plan;
    public final long balanceCents;
    public final long memberSince;
    public final Archive archive;
    public final List<Limit> limits;
    public final Referral referral;
    public final Links links;
    /** What it was read from, to be stored as it came. */
    final JsonObject json;

    public static final class Plan {
        public final String tier;
        public final String name;
        /** 0 when it doesn't end. */
        public final long until;
        public final boolean trial;
        public final boolean gift;
        public final boolean autoRenew;

        private Plan(JsonObject json) {
            tier = AetherJson.text(json, "tier");
            name = AetherJson.text(json, "name");
            until = AetherJson.number(json, "until");
            trial = AetherJson.flag(json, "trial");
            gift = AetherJson.flag(json, "gift");
            autoRenew = AetherJson.flag(json, "auto_renew");
        }
    }

    public static final class Archive {
        public final long messages;
        public final long chats;
        public final long vaultEntries;

        private Archive(JsonObject json) {
            messages = AetherJson.number(json, "messages");
            chats = AetherJson.number(json, "chats");
            vaultEntries = AetherJson.number(json, "vault_entries");
        }
    }

    public static final class Limit {
        public final String key;
        /** -1 for no ceiling. */
        public final long limit;
        /** Null when the server doesn't count it. */
        public final Long used;

        private Limit(JsonObject json) {
            key = AetherJson.string(AetherJson.required(json, "key"));
            limit = AetherJson.number(AetherJson.required(json, "limit"));
            used = AetherJson.has(json, "used") ? AetherJson.number(json, "used") : null;
        }
    }

    public static final class Referral {
        public final long invited;
        public final long earnedCents;
        public final int percent;

        private Referral(JsonObject json) {
            invited = AetherJson.number(json, "invited");
            earnedCents = AetherJson.number(json, "earned_cents");
            percent = AetherJson.integer(json, "percent");
        }
    }

    /** Null when the server has none. */
    public static final class Links {
        public final String store;
        public final String topup;
        public final String invite;

        private Links(JsonObject json) {
            store = AetherJson.string(json, "store");
            topup = AetherJson.string(json, "topup");
            invite = AetherJson.string(json, "invite");
        }
    }

    private AetherOverview(JsonObject json) {
        this.json = json;
        plan = new Plan(AetherJson.requiredObject(json, "plan"));
        balanceCents = AetherJson.number(json, "balance_cents");
        memberSince = AetherJson.number(json, "member_since");
        archive = new Archive(AetherJson.requiredObject(json, "archive"));
        limits = AetherJson.list(json, "limits", limit -> new Limit(limit.getAsJsonObject()));
        referral = new Referral(AetherJson.requiredObject(json, "referral"));
        links = new Links(AetherJson.requiredObject(json, "links"));
    }

    static AetherOverview parse(JsonObject json) {
        return new AetherOverview(json);
    }
}
