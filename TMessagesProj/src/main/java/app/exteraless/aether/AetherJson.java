package app.exteraless.aether;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Reads the fields of the contract. A field that isn't there has an empty value,
 * one of another type throws a {@link RuntimeException}: the answer can't be relied on then.
 */
final class AetherJson {

    private AetherJson() {
    }

    static boolean has(JsonObject json, String name) {
        JsonElement value = json.get(name);
        return value != null && !value.isJsonNull();
    }

    /** Throws when the field isn't there. */
    static JsonElement required(JsonObject json, String name) {
        if (!has(json, name)) {
            throw new JsonParseException("no " + name);
        }
        return json.get(name);
    }

    static String string(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new JsonParseException("not a string");
        }
        return value.getAsString();
    }

    static long number(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("not a number");
        }
        return value.getAsLong();
    }

    static boolean flag(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new JsonParseException("not a boolean");
        }
        return value.getAsBoolean();
    }

    /** Null when absent. */
    static String string(JsonObject json, String name) {
        return has(json, name) ? string(json.get(name)) : null;
    }

    /** Empty when absent. */
    static String text(JsonObject json, String name) {
        String value = string(json, name);
        return value != null ? value : "";
    }

    static long number(JsonObject json, String name) {
        return has(json, name) ? number(json.get(name)) : 0;
    }

    static int integer(JsonObject json, String name) {
        return Math.toIntExact(number(json, name));
    }

    static boolean flag(JsonObject json, String name) {
        return has(json, name) && flag(json.get(name));
    }

    /** Null when absent. */
    static JsonObject object(JsonObject json, String name) {
        return has(json, name) ? json.get(name).getAsJsonObject() : null;
    }

    static JsonObject requiredObject(JsonObject json, String name) {
        return required(json, name).getAsJsonObject();
    }

    /** Empty when absent. */
    static <T> List<T> list(JsonObject json, String name, Function<JsonElement, T> parse) {
        return has(json, name) ? list(json.get(name).getAsJsonArray(), parse) : new ArrayList<>();
    }

    /** Leaves out what the parser returns null for. */
    static <T> List<T> list(JsonArray array, Function<JsonElement, T> parse) {
        List<T> result = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            T value = parse.apply(element);
            if (value != null) {
                result.add(value);
            }
        }
        return result;
    }
}
