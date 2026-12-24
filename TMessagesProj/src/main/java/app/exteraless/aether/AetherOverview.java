package app.exteraless.aether;

import com.google.gson.JsonObject;

import java.util.List;

/** The numbers of the account. */
final class AetherOverview {

    final Plan plan;
    final long balanceCents;
    final long memberSince;
    final Archive archive;
    final List<Limit> limits;
    final Referral referral;
    final Links links;

    static final class Plan {
        final String tier;
        final String name;
        /** 0 when it doesn't end. */
        final long until;
        final boolean trial;
        final boolean gift;
        final boolean autoRenew;

        private Plan(JsonObject json) {
            tier = AetherJson.text(json, "tier");
            name = AetherJson.text(json, "name");
            until = AetherJson.number(json, "until");
            trial = AetherJson.flag(json, "trial");
            gift = AetherJson.flag(json, "gift");
            autoRenew = AetherJson.flag(json, "auto_renew");
        }
    }

    static final class Archive {
        final long messages;
        final long chats;
        final long vaultEntries;

        private Archive(JsonObject json) {
            messages = AetherJson.number(json, "messages");
            chats = AetherJson.number(json, "chats");
            vaultEntries = AetherJson.number(json, "vault_entries");
        }
    }

    static final class Limit {
        final String key;
        /** -1 for no ceiling. */
        final long limit;
        /** Null when the server doesn't count it. */
        final Long used;

        private Limit(JsonObject json) {
            key = AetherJson.string(AetherJson.required(json, "key"));
            limit = AetherJson.number(AetherJson.required(json, "limit"));
            used = AetherJson.has(json, "used") ? AetherJson.number(json, "used") : null;
        }
    }

    static final class Referral {
        final long invited;
        final long earnedCents;
        final int percent;

        private Referral(JsonObject json) {
            invited = AetherJson.number(json, "invited");
            earnedCents = AetherJson.number(json, "earned_cents");
            percent = AetherJson.integer(json, "percent");
        }
    }

    /** Null when the server has none. */
    static final class Links {
        final String store;
        final String topup;
        final String invite;

        private Links(JsonObject json) {
            store = AetherJson.string(json, "store");
            topup = AetherJson.string(json, "topup");
            invite = AetherJson.string(json, "invite");
        }
    }

    private AetherOverview(JsonObject json) {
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
