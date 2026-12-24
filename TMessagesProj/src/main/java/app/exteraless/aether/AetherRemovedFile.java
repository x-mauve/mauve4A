package app.exteraless.aether;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The list of removed messages as text, to be carried to another phone. Has numbers of chats and
 * messages, no texts and no names.
 */
final class AetherRemovedFile {

    static final int SCHEMA_VERSION = 1;

    /** The end of the year 9999, in Unix seconds. Anything later is not a time. */
    private static final long MAX_TIME = 253_402_300_799L;

    enum Problem { NONE, NOT_A_LIST, ANOTHER_ACCOUNT, NEWER }

    static final class Parsed {
        final Problem problem;
        /** Empty when there is a problem, like the ranges. */
        final List<AetherRemoved.Message> messages;
        final List<AetherRemoved.Range> ranges;

        private Parsed(Problem problem, List<AetherRemoved.Message> messages, List<AetherRemoved.Range> ranges) {
            this.problem = problem;
            this.messages = messages;
            this.ranges = ranges;
        }

        private static Parsed failed(Problem problem) {
            return new Parsed(problem, new ArrayList<>(), new ArrayList<>());
        }
    }

    private AetherRemovedFile() {
    }

    static String write(long userId, List<AetherRemoved.Message> messages, List<AetherRemoved.Range> ranges) {
        JsonObject json = new JsonObject();
        json.addProperty("schema_version", SCHEMA_VERSION);
        json.addProperty("user_id", userId);
        JsonArray messageArray = new JsonArray();
        for (AetherRemoved.Message message : messages) {
            JsonObject record = new JsonObject();
            record.addProperty("peer", message.peer);
            record.addProperty("id", message.id);
            record.addProperty("removed", message.removed);
            record.addProperty("changed_at", message.changedAt);
            messageArray.add(record);
        }
        json.add("messages", messageArray);
        JsonArray rangeArray = new JsonArray();
        for (AetherRemoved.Range range : ranges) {
            JsonObject record = new JsonObject();
            record.addProperty("peer", range.peer);
            record.addProperty("from", range.from);
            record.addProperty("to", range.to);
            record.addProperty("removed", range.removed);
            record.addProperty("changed_at", range.changedAt);
            rangeArray.add(record);
        }
        json.add("ranges", rangeArray);
        return json.toString();
    }

    /** Leaves out broken records. */
    static Parsed read(long userId, String json) {
        try {
            JsonObject file = JsonParser.parseString(json).getAsJsonObject();
            long version = integer(file, "schema_version", 1, Long.MAX_VALUE);
            // First: a newer format may name the account in another way
            if (version > SCHEMA_VERSION) {
                return Parsed.failed(Problem.NEWER);
            }
            if (integer(file, "user_id", 1, Long.MAX_VALUE) != userId) {
                return Parsed.failed(Problem.ANOTHER_ACCOUNT);
            }
            return new Parsed(Problem.NONE, records(file, "messages", AetherRemovedFile::message),
                    records(file, "ranges", AetherRemovedFile::range));
        } catch (RuntimeException e) {
            return Parsed.failed(Problem.NOT_A_LIST);
        }
    }

    private static <T> List<T> records(JsonObject file, String name, Function<JsonObject, T> parse) {
        return AetherJson.list(file, name, element -> {
            try {
                return parse.apply(element.getAsJsonObject());
            } catch (RuntimeException e) {
                return null;
            }
        });
    }

    private static AetherRemoved.Message message(JsonObject json) {
        return new AetherRemoved.Message(peer(json), (int) integer(json, "id", 1, Integer.MAX_VALUE), isRemoved(json), changedAt(json));
    }

    private static AetherRemoved.Range range(JsonObject json) {
        int from = (int) integer(json, "from", 0, Integer.MAX_VALUE);
        return new AetherRemoved.Range(peer(json), from, (int) integer(json, "to", from, Integer.MAX_VALUE), isRemoved(json), changedAt(json));
    }

    private static long peer(JsonObject json) {
        return integer(json, "peer", 1, Long.MAX_VALUE);
    }

    private static boolean isRemoved(JsonObject json) {
        return AetherJson.flag(AetherJson.required(json, "removed"));
    }

    private static long changedAt(JsonObject json) {
        return integer(json, "changed_at", 1, MAX_TIME);
    }

    /** Throws for anything that isn't a whole number between both ends. */
    private static long integer(JsonObject json, String name, long min, long max) {
        JsonElement value = AetherJson.required(json, name);
        AetherJson.number(value);
        long number = value.getAsBigDecimal().longValueExact();
        if (number < min || number > max) {
            throw new IllegalArgumentException(name);
        }
        return number;
    }
}
