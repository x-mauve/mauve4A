package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

public class OrbitConfigTest {

    private static final String FULL = "{"
            + "\"modules\": {\"badges\": {\"version\": 1}, \"clients\": {\"version\": 1, \"mark\": {\"emoji_id\": 5368324170671202286, \"text\": \"Mauve user\"}}},"
            + "\"features\": {\"feed\": {\"enabled\": false}, \"glyph\": {\"enabled\": true},"
            + " \"player.online_lyrics\": {\"enabled\": false, \"max_version_code\": 10201}},"
            + "\"client_versions\": {\"recommended\": {\"version_code\": 10205, \"version_name\": \"1.0.2\"},"
            + " \"minimum\": {\"version_code\": 10200, \"version_name\": \"1.0.0\"}, \"release_url\": \"https://example.com/latest\"},"
            + "\"refresh_interval_seconds\": 7200, \"lookup\": {\"max_ids\": 50, \"cache_ttl_seconds\": 900}}";

    private static OrbitConfig parse(String json, int versionCode) {
        return OrbitConfig.parse(JsonParser.parseString(json).getAsJsonObject(), versionCode);
    }

    @Test
    public void readsTheContractExample() {
        OrbitConfig config = parse(FULL, 10200);
        assertTrue(config.hasModule("badges"));
        assertFalse(config.hasModule("backup"));
        assertEquals(5368324170671202286L, OrbitConfig.number(OrbitConfig.object(config.module("clients"), "mark"), "emoji_id", 0));
        assertEquals(10205, config.recommended.code);
        assertEquals("1.0.0", config.minimum.name);
        assertEquals("https://example.com/latest", config.releaseUrl);
        assertEquals(7200, config.refreshIntervalSeconds);
        assertEquals(50, config.lookupMaxIds);
        assertEquals(900, config.lookupTtlSeconds);
    }

    @Test
    public void switchesFeaturesByVersion() {
        OrbitConfig config = parse(FULL, 10201);
        assertTrue(config.isFeatureOff("feed"));
        assertTrue(config.isFeatureOff("player.online_lyrics"));
        assertFalse(config.isFeatureOff("player"));
        assertFalse(config.isFeatureOff("glyph"));
        assertFalse(config.isFeatureOff("unknown"));
        assertFalse(parse(FULL, 10202).isFeatureOff("player.online_lyrics"));
    }

    @Test
    public void parentSwitchesOffItsChildren() {
        OrbitConfig config = parse("{\"features\": {\"player\": {\"enabled\": false}, \"player.online_lyrics\": {\"enabled\": true}}}", 1);
        assertTrue(config.isFeatureOff("player.online_lyrics"));
        assertTrue(config.isFeatureOff("player"));
        assertFalse(config.isFeatureOff("playerish"));
    }

    @Test
    public void ignoresWhatItDoesNotUnderstand() {
        OrbitConfig config = parse("{\"modules\": {\"badges\": 1, \"future\": {}}, \"features\": {\"feed\": false, \"ai\": {\"enabled\": \"no\"}},"
                + "\"client_versions\": {\"minimum\": null, \"release_url\": \"http://example.com\"}, \"lookup\": {\"max_ids\": 100000}, \"later\": []}", 1);
        assertFalse(config.hasModule("badges"));
        assertTrue(config.hasModule("future"));
        assertFalse(config.isFeatureOff("feed"));
        assertFalse(config.isFeatureOff("ai"));
        assertNull(config.minimum);
        assertNull(config.releaseUrl);
        assertEquals(100, config.lookupMaxIds);
        assertEquals(3600, config.refreshIntervalSeconds);
    }

    @Test
    public void emptyConfigTurnsNothingOff() {
        OrbitConfig config = parse("{}", 1);
        assertFalse(config.isFeatureOff("feed"));
        assertFalse(config.hasModule("badges"));
        assertNull(config.recommended);
    }
}
