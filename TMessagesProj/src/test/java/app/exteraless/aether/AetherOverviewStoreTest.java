package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.FakePreferences;

public class AetherOverviewStoreTest {

    private static final long USER = 1;
    private static final long OTHER = 2;

    private final FakePreferences preferences = new FakePreferences();
    private final AetherOverview overview = TestOverview.withLimits(TestOverview.limit("vault:entries", 250, 12));
    private long now = 1_800_000_000_000L;
    private final AetherOverviewStore store = start();

    /** What the next start of the app sees. */
    private AetherOverviewStore start() {
        return new AetherOverviewStore(preferences, () -> now);
    }

    @Test
    public void keepsTheLastAnswer() {
        assertNull(store.last(USER));
        store.save(USER, overview);
        AetherOverview last = start().last(USER);
        assertEquals("pro", last.plan.tier);
        assertEquals(420, last.balanceCents);
        assertEquals(Long.valueOf(12), last.limits.get(0).used);
        assertEquals("https://t.me/aetherBot?start=store", last.links.store);
        assertNull(store.last(OTHER));
    }

    @Test
    public void isStaleAfterAMinute() {
        assertTrue(store.isStale(USER));
        store.save(USER, overview);
        assertFalse(store.isStale(USER));
        assertTrue(store.isStale(OTHER));
        now += AetherOverviewStore.FRESH - 1;
        assertFalse(start().isStale(USER));
        now++;
        assertTrue(store.isStale(USER));
        assertNotNull(store.last(USER));
    }

    @Test
    public void isStaleWhenTheClockWentBack() {
        store.save(USER, overview);
        now -= 1;
        assertTrue(store.isStale(USER));
    }

    @Test
    public void aBrokenCopyIsNoCopy() {
        store.save(USER, overview);
        String key = preferences.getAll().keySet().stream()
                .filter(name -> preferences.getAll().get(name) instanceof String).findFirst().get();
        for (String garbage : new String[]{"", "{", "[]", "5", "{}", "{\"plan\":5}"}) {
            preferences.edit().putString(key, garbage).apply();
            assertNull(garbage, store.last(USER));
            assertTrue(garbage, store.isStale(USER));
        }
        preferences.edit().putInt(key, 5).apply();
        assertNull(store.last(USER));
    }

    @Test
    public void forgetsOneAccount() {
        store.save(USER, overview);
        store.save(OTHER, overview);
        store.forget(USER);
        assertNull(store.last(USER));
        assertTrue(store.isStale(USER));
        assertNotNull(store.last(OTHER));
    }

    @Test
    public void anExpiredCopyIsKeptAndStale() {
        store.save(USER, overview);
        store.save(OTHER, overview);
        store.expire(USER);
        assertTrue(store.isStale(USER));
        assertEquals("pro", store.last(USER).plan.tier);
        assertFalse(store.isStale(OTHER));
        store.save(USER, overview);
        assertFalse(store.isStale(USER));
    }
}
