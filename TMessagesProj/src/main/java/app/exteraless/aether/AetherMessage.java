package app.exteraless.aether;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** A deleted message as the server has it. Times are Unix seconds. */
public final class AetherMessage {

    long peer;
    int messageId;
    long from;
    boolean out;
    long date;
    /** 0 when it was never edited. */
    long editDate;
    long deletedAt;
    String text = "";
    List<Entity> entities = new ArrayList<>();
    /** 0 when it isn't a reply. */
    int replyToMessageId;
    /** Null when it wasn't forwarded. */
    Forward forward;
    /** Null when it had no attachment. */
    String mediaType;
    /** Empty outside an album. */
    String groupedId = "";
    boolean hasHistory;

    /** Offsets are UTF-16 code units, like in Java. */
    static final class Entity {
        String type;
        int offset;
        int length;
        /** Null when the type has none, like the next two. */
        String language;
        String url;
        String customEmojiId;
        long userId;
    }

    static final class Forward {
        long fromId;
        String fromName;
        long date;
    }

    /** One state of an edited message. */
    public static final class Version {
        String text;
        List<Entity> entities;
        /** Null when it had no attachment. */
        String mediaType;
        /** When another version took its place. */
        public long editedAt;
        public boolean current;
    }

    /** Whether there is nothing to show. */
    boolean isEmpty() {
        return text.isEmpty() && mediaType == null;
    }

    /** Null when the peer or the number is missing: there is no place for such a message. */
    static AetherMessage parse(JsonObject json) {
        if (!AetherJson.has(json, "peer") || !AetherJson.has(json, "message_id")) {
            return null;
        }
        AetherMessage message = new AetherMessage();
        message.peer = AetherJson.number(json, "peer");
        message.messageId = AetherJson.integer(json, "message_id");
        message.from = AetherJson.number(json, "from");
        message.out = AetherJson.flag(json, "out");
        message.date = AetherJson.number(json, "date");
        message.editDate = AetherJson.number(json, "edit_date");
        message.deletedAt = AetherJson.number(json, "deleted_at");
        message.text = AetherJson.text(json, "text");
        message.entities = AetherJson.list(json, "entities", entity -> parseEntity(entity.getAsJsonObject()));
        message.replyToMessageId = AetherJson.integer(json, "reply_to_message_id");
        message.forward = parseForward(AetherJson.object(json, "forward"));
        message.mediaType = parseMediaType(json);
        message.groupedId = AetherJson.text(json, "grouped_id");
        message.hasHistory = AetherJson.flag(json, "has_history");
        return message;
    }

    static Version parseVersion(JsonObject json) {
        Version version = new Version();
        version.text = AetherJson.text(json, "text");
        version.entities = AetherJson.list(json, "entities", entity -> parseEntity(entity.getAsJsonObject()));
        version.mediaType = parseMediaType(json);
        version.editedAt = AetherJson.number(json, "edited_at");
        version.current = AetherJson.flag(json, "current");
        return version;
    }

    /** The cache stores entities as they came. */
    static List<Entity> parseEntities(JsonArray json) {
        return json != null ? AetherJson.list(json, entity -> parseEntity(entity.getAsJsonObject())) : new ArrayList<>();
    }

    /** Fields without a value are left out, so that the result reads back the same. */
    static JsonArray toJson(List<Entity> entities) {
        JsonArray result = new JsonArray();
        for (Entity entity : entities) {
            JsonObject json = new JsonObject();
            json.addProperty("type", entity.type);
            json.addProperty("offset", entity.offset);
            json.addProperty("length", entity.length);
            if (entity.language != null) {
                json.addProperty("language", entity.language);
            }
            if (entity.url != null) {
                json.addProperty("url", entity.url);
            }
            if (entity.customEmojiId != null) {
                json.addProperty("custom_emoji_id", entity.customEmojiId);
            }
            if (entity.userId != 0) {
                json.addProperty("user_id", entity.userId);
            }
            result.add(json);
        }
        return result;
    }

    private static Entity parseEntity(JsonObject json) {
        Entity entity = new Entity();
        entity.type = AetherJson.text(json, "type");
        entity.offset = AetherJson.integer(json, "offset");
        entity.length = AetherJson.integer(json, "length");
        entity.language = AetherJson.string(json, "language");
        entity.url = AetherJson.string(json, "url");
        entity.customEmojiId = AetherJson.string(json, "custom_emoji_id");
        entity.userId = AetherJson.number(json, "user_id");
        return entity;
    }

    private static Forward parseForward(JsonObject json) {
        if (json == null) {
            return null;
        }
        Forward forward = new Forward();
        forward.fromId = AetherJson.number(json, "from_id");
        forward.fromName = AetherJson.text(json, "from_name");
        forward.date = AetherJson.number(json, "date");
        return forward;
    }

    private static String parseMediaType(JsonObject json) {
        JsonObject media = AetherJson.object(json, "media");
        return media != null ? AetherJson.string(media, "type") : null;
    }
}
