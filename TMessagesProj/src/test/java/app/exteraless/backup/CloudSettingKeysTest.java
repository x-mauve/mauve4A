package app.exteraless.backup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CloudSettingKeysTest {

    @Test
    public void keepsSecretsOnTheDevice() {
        for (String key : new String[]{"LlmApiKey", "LlmProviderVertexKey", "TranscribeProviderCfApiToken", "TranscribeProviderCfAccountID",
                "GoogleCloudTransKey", "DeepLTranslateKey", "PushServiceTypeUnifiedWebPushAuthSecret", "PushServiceTypeUnifiedSimple"}) {
            assertTrue(key, CloudSettingKeys.isLocalOnly(key));
        }
    }

    @Test
    public void keepsPersonalDataOnTheDevice() {
        for (String key : new String[]{"CustomFilteredUsersData", "RegexChatFiltersData", "OEPillWeatherAddress"}) {
            assertTrue(key, CloudSettingKeys.isLocalOnly(key));
        }
    }

    @Test
    public void letsOrdinarySettingsThrough() {
        for (String key : new String[]{"OEShowClientMark", "HideKeyboardOnChatScroll", "LlmModelName", "RegexFiltersData"}) {
            assertFalse(key, CloudSettingKeys.isLocalOnly(key));
        }
    }
}
