package app.exteraless.backup;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.json.JSONException;
import org.telegram.messenger.ApplicationLoader;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import tw.nekomimi.nekogram.helpers.SettingsBackupHelper;

/**
 * The settings of this device as the flat map stored in the cloud.
 *
 * Mauve's own settings keep their key. Telegram's are prefixed with the name of
 * their file. Longs and floats carry a suffix, like in the backup file: JSON has
 * a single number type, and reading a preference as the wrong one crashes. Keys
 * are never renamed and never change their type.
 */
final class CloudSettings {

    private static final String MAUVE_PREFS = "nkmrcfg";
    private static final String MAIN_PREFS = "mainconfig";
    private static final String MAIN_PREFIX = MAIN_PREFS + ".";
    private static final String LONG_SUFFIX = "_long";
    private static final String FLOAT_SUFFIX = "_float";

    /** Settings of the Telegram app worth moving to another device. */
    private static final Set<String> MAIN_KEYS = new HashSet<>(Arrays.asList(
            "saveToGallery", "autoplayGifs", "autoplayVideo", "mapPreviewType", "raiseToSpeak", "customTabs",
            "directShare", "shuffleMusic", "playOrderReversed", "inappCamera", "repeatMode", "fontSize",
            "bubbleRadius", "ivFontSize", "allowBigEmoji", "streamMedia", "saveStreamMedia", "smoothKeyboard",
            "pauseMusicOnRecord", "streamAllVideo", "streamMkv", "suggestStickers", "sortContactsByName",
            "sortFilesByName", "useThreeLinesLayout", "archiveHidden", "distanceSystemType", "loopStickers",
            "keepMedia", "noStatusBar", "disableVoiceAudioEffects", "chatSwipeAction", "selectedAutoNightType",
            "autoNightBrighnessThreshold", "autoNightDayStartTime", "autoNightDayEndTime", "lang_code"
    ));

    private CloudSettings() {
    }

    /** True for keys this version uploads or keeps out of the cloud on purpose. */
    static Predicate<String> knownKeys() {
        Set<String> mauve = SettingsBackupHelper.getConfigTypes().keySet();
        return key -> {
            String name = withoutSuffix(key);
            if (name.startsWith(MAIN_PREFIX)) {
                return MAIN_KEYS.contains(name.substring(MAIN_PREFIX.length()));
            }
            return mauve.contains(name) || CloudSettingKeys.isLocalOnly(name);
        };
    }

    /** Whether a change of this mauve setting should reach the cloud. */
    static boolean isSynced(String key) {
        return key == null || !CloudSettingKeys.isLocalOnly(key) && SettingsBackupHelper.getConfigTypes().containsKey(key);
    }

    static JsonObject collect() {
        JsonObject result = new JsonObject();
        Set<String> mauve = SettingsBackupHelper.getConfigTypes().keySet();
        for (Map.Entry<String, ?> entry : prefs(MAUVE_PREFS).getAll().entrySet()) {
            if (mauve.contains(entry.getKey()) && !CloudSettingKeys.isLocalOnly(entry.getKey())) {
                add(result, entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<String, ?> entry : prefs(MAIN_PREFS).getAll().entrySet()) {
            if (MAIN_KEYS.contains(entry.getKey())) {
                add(result, MAIN_PREFIX + entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    private static void add(JsonObject json, String key, Object value) {
        if (value instanceof Boolean) {
            json.addProperty(key, (Boolean) value);
        } else if (value instanceof Integer) {
            json.addProperty(key, (Integer) value);
        } else if (value instanceof Long) {
            json.addProperty(key + LONG_SUFFIX, (Long) value);
        } else if (value instanceof Float) {
            json.addProperty(key + FLOAT_SUFFIX, (Float) value);
        } else if (value instanceof String) {
            json.addProperty(key, (String) value);
        }
    }

    /** Replaces the settings of this device. Known keys missing from the copy go back to their defaults. */
    @SuppressLint("ApplySharedPref")
    static void apply(JsonObject settings) throws JSONException {
        Set<String> mauve = SettingsBackupHelper.getConfigTypes().keySet();
        SharedPreferences.Editor editor = prefs(MAUVE_PREFS).edit();
        for (String key : mauve) {
            if (!CloudSettingKeys.isLocalOnly(key)) {
                editor.remove(key);
            }
        }
        editor.commit();
        editor = prefs(MAIN_PREFS).edit();
        for (String key : MAIN_KEYS) {
            editor.remove(key);
        }
        editor.commit();

        JsonObject mauveSettings = new JsonObject();
        JsonObject mainSettings = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : settings.entrySet()) {
            String key = entry.getKey();
            String name = withoutSuffix(key);
            if (name.startsWith(MAIN_PREFIX)) {
                if (MAIN_KEYS.contains(name.substring(MAIN_PREFIX.length()))) {
                    mainSettings.add(key.substring(MAIN_PREFIX.length()), entry.getValue());
                }
            } else if (mauve.contains(name) && !CloudSettingKeys.isLocalOnly(name)) {
                mauveSettings.add(key, entry.getValue());
            }
        }
        JsonObject files = new JsonObject();
        files.add(MAUVE_PREFS, mauveSettings);
        files.add(MAIN_PREFS, mainSettings);
        SettingsBackupHelper.importSettings(files);
    }

    private static String withoutSuffix(String key) {
        if (key.endsWith(LONG_SUFFIX)) {
            return key.substring(0, key.length() - LONG_SUFFIX.length());
        }
        if (key.endsWith(FLOAT_SUFFIX)) {
            return key.substring(0, key.length() - FLOAT_SUFFIX.length());
        }
        return key;
    }

    private static SharedPreferences prefs(String name) {
        return ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE);
    }
}
