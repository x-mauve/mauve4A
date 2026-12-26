package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import app.exteraless.aether.AetherLimits.Section;

public class AetherLimitsTest {

    /** The order of the canvas. */
    private static final List<String> KEYS = List.of("messages:stored", "chats:tracked", "vault:entries", "actions:saved",
            "search:daily", "export:weekly", "portrait:weekly", "search:filters", "export:messages", "history:versions", "plugin:apps");

    private static AetherOverview overview(List<String> keys) {
        List<String> limits = new ArrayList<>();
        for (String key : keys) {
            limits.add(TestOverview.limit(key, 10, 1));
        }
        return TestOverview.withLimits(String.join(",", limits));
    }

    private static List<String> keys(List<AetherLimits.Row> rows) {
        List<String> keys = new ArrayList<>();
        for (AetherLimits.Row row : rows) {
            keys.add(row.key);
        }
        return keys;
    }

    private static AetherLimits.Row row(String limit) {
        return AetherLimits.row(TestOverview.withLimits(limit), "vault:entries");
    }

    @Test
    public void groupsTheLimitsLikeTheCanvas() {
        List<String> reversed = new ArrayList<>(KEYS);
        Collections.reverse(reversed);
        for (List<String> order : Arrays.asList(KEYS, reversed)) {
            Map<Section, List<AetherLimits.Row>> sections = AetherLimits.sections(overview(order));
            assertEquals(List.of(Section.ARCHIVE, Section.DAY, Section.WEEK, Section.AT_ONCE), new ArrayList<>(sections.keySet()));
            assertEquals(KEYS.subList(0, 4), keys(sections.get(Section.ARCHIVE)));
            assertEquals(KEYS.subList(4, 5), keys(sections.get(Section.DAY)));
            assertEquals(KEYS.subList(5, 7), keys(sections.get(Section.WEEK)));
            assertEquals(KEYS.subList(7, 11), keys(sections.get(Section.AT_ONCE)));
            assertEquals(11, AetherLimits.count(overview(order)));
        }
    }

    @Test
    public void leavesOutWhatItDoesNotKnow() {
        AetherOverview overview = overview(List.of("voice:daily", "search:daily", "search:daily"));
        assertEquals(Collections.singleton(Section.DAY), AetherLimits.sections(overview).keySet());
        assertEquals(1, AetherLimits.count(overview));
        assertNull(AetherLimits.row(overview, "vault:entries"));
        assertEquals(0, AetherLimits.count(overview(Collections.emptyList())));
    }

    @Test
    public void knowsHowFullItIs() {
        assertEquals(0.048f, row(TestOverview.limit("vault:entries", 250, 12)).part(), 0.0001f);
        assertEquals(1f, row(TestOverview.limit("vault:entries", 250, 300)).part(), 0f);
        assertEquals(0f, row(TestOverview.limit("vault:entries", 0, 0)).part(), 0f);
        assertEquals(0f, row(TestOverview.limit("vault:entries", 250)).part(), 0f);
        // What a bigger plan left behind
        assertEquals(1f, row(TestOverview.limit("vault:entries", 0, 5)).part(), 0f);
        assertFalse(row(TestOverview.limit("vault:entries", 0, 0)).isUnlimited());
        AetherLimits.Row unlimited = row(TestOverview.limit("vault:entries", -1, 12));
        assertTrue(unlimited.isUnlimited());
        assertEquals(0f, unlimited.part(), 0f);
        assertEquals(Long.valueOf(12), unlimited.used);
    }

    @Test
    public void countsOnlyWhatAddsUp() {
        assertTrue(row(TestOverview.limit("vault:entries", 250, 0)).isCounted());
        assertFalse(row(TestOverview.limit("vault:entries", 250)).isCounted());
        assertFalse(AetherLimits.row(TestOverview.withLimits(TestOverview.limit("search:filters", 7, 2)), "search:filters").isCounted());
    }
}
