package app.exteraless.backup;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * What must stay on the device while the cloud backup isn't encrypted.
 *
 * A key left out here is neither uploaded nor touched by a restore.
 */
final class CloudSettingKeys {

    /** Say something about the user's chats, contacts or whereabouts. */
    private static final Set<String> PERSONAL = new HashSet<>(Arrays.asList(
            "RegexChatFiltersData",
            "RegexFiltersExcludedDialogs",
            "CustomFilteredUsersData",
            "BlockedChannelsData",
            "OEGlyphRules",
            "OEGeneralBotPrivacyUserId",
            "OEPillWeatherLat",
            "OEPillWeatherLon",
            "OEPillWeatherAddress"
    ));

    /** Make sense only on the device that wrote them. */
    private static final Set<String> DEVICE = new HashSet<>(Arrays.asList(
            "cache_path",
            "OEPillLastActiveId",
            "OEPillGoldPriceCache",
            "OEPillGoldPriceCacheTime",
            "OEPillRatesCache",
            "OEPillRatesCacheTime"
    ));

    private CloudSettingKeys() {
    }

    static boolean isLocalOnly(String key) {
        return PERSONAL.contains(key) || DEVICE.contains(key) || isSecret(key);
    }

    static boolean isSecret(String key) {
        return key.endsWith("Key") || key.contains("Token") || key.contains("AccountID")
                || key.contains("Secret") || key.contains("Password") || key.startsWith("PushServiceTypeUnified");
    }
}
