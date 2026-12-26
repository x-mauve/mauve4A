package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class AetherHistoryTest {

    private static final long ME = 1;
    private static final long OTHER_ME = 2;
    private static final long PEER = 7;
    private static final int EDITED = 1764633600;

    /** Runs what it was given only when the test says so. */
    private static final class ByHand extends ArrayDeque<Runnable> {
        void runAll() {
            while (!isEmpty()) {
                remove().run();
            }
        }
    }

    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private final List<String> asked = new ArrayList<>();
    private final ByHand background = new ByHand();
    private final ByHand ui = new ByHand();
    private final List<AetherApi.Result<AetherApi.History>> answers = new ArrayList<>();
    private final AetherHistory history = new AetherHistory((userId, peer, messageId) -> {
        asked.add(userId + ":" + peer + ":" + messageId);
        return api.history(new AetherHttp.Signer("d1", FakeAether.privateKey()), peer, messageId);
    }, background::add, ui::add);

    private void answer(String text, boolean truncated) {
        answer(text, EDITED + 1, truncated);
    }

    /** @param editedAt when the server saw the last edit, 0 for a message it knows no edits of */
    private void answer(String text, int editedAt, boolean truncated) {
        server.answer(200, "{\"ok\":true,\"data\":{\"versions\":[" + version(text, 0, true)
                + (editedAt != 0 ? "," + version("before", editedAt, false) + "," + version("first", 1, false) : "")
                + "],\"depth\":50,\"truncated\":" + truncated + "}}");
    }

    private static String version(String text, int editedAt, boolean current) {
        return "{\"text\":\"" + text + "\",\"entities\":[],\"media\":null,\"edited_at\":" + editedAt + ",\"current\":" + current + "}";
    }

    private void refuse(int status, String code) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"}}");
    }

    private Runnable load(long userId, int messageId, int editDate) {
        return history.load(userId, PEER, messageId, editDate, answers::add);
    }

    private void loadNow(long userId, int messageId, int editDate) {
        load(userId, messageId, editDate);
        background.runAll();
        ui.runAll();
    }

    private AetherApi.Result<AetherApi.History> last() {
        return answers.get(answers.size() - 1);
    }

    @Test
    public void asksOnce() {
        answer("a", false);
        loadNow(ME, 5, EDITED);
        load(ME, 5, EDITED);
        // From memory it comes at once, so nothing flickers
        assertEquals(2, answers.size());
        assertSame(answers.get(0).value, answers.get(1).value);
        assertEquals("a", last().value.versions.get(0).text);
        assertEquals(List.of("1:7:5"), asked);
    }

    @Test
    public void asksAgainAfterAnotherEdit() {
        answer("a", false);
        loadNow(ME, 5, EDITED);
        answer("b", false);
        loadNow(ME, 5, EDITED + 1);
        assertEquals("b", last().value.versions.get(0).text);
        assertEquals(2, asked.size());
        load(ME, 5, EDITED + 1);
        assertEquals("b", last().value.versions.get(0).text);
        assertEquals(2, asked.size());
    }

    /** Another plan would show more of it. */
    @Test
    public void asksAgainForACutHistory() {
        answer("a", true);
        loadNow(ME, 5, EDITED);
        answer("b", false);
        loadNow(ME, 5, EDITED);
        assertEquals("b", last().value.versions.get(0).text);
    }

    /** Aether hears about an edit a moment later than this phone. */
    @Test
    public void asksAgainUntilTheLastEditIsThere() {
        answer("a", 0, false);
        loadNow(ME, 5, EDITED);
        answer("a", EDITED - 100, false);
        loadNow(ME, 5, EDITED);
        assertEquals("a", last().value.versions.get(0).text);
        answer("b", EDITED, false);
        loadNow(ME, 5, EDITED);
        assertEquals("b", last().value.versions.get(0).text);
        load(ME, 5, EDITED);
        assertEquals("b", last().value.versions.get(0).text);
        assertEquals(3, asked.size());
    }

    @Test
    public void doesNotRememberErrors() {
        refuse(429, "rate_limited");
        loadNow(ME, 5, EDITED);
        assertEquals(AetherError.Kind.RATE_LIMITED, last().error.kind);
        refuse(404, "not_found");
        loadNow(ME, 5, EDITED);
        assertEquals(AetherError.Kind.NOT_FOUND, last().error.kind);
        answer("a", false);
        loadNow(ME, 5, EDITED);
        assertTrue(last().isSuccessful());
    }

    @Test
    public void aCancelledLoadSaysNothing() {
        answer("a", false);
        Runnable cancel = load(ME, 5, EDITED);
        background.runAll();
        cancel.run();
        ui.runAll();
        assertTrue(answers.isEmpty());
        refuse(500, "internal");
        cancel = load(ME, 6, EDITED);
        cancel.run();
        background.runAll();
        ui.runAll();
        assertTrue(answers.isEmpty());
    }

    @Test
    public void keepsFiftyMessages() {
        for (int id = 1; id <= AetherHistory.KEPT; id++) {
            answer("a" + id, false);
            loadNow(ME, id, EDITED);
        }
        // Read again, so the second message is the oldest one now
        load(ME, 1, EDITED);
        assertEquals(AetherHistory.KEPT, asked.size());
        answer("new", false);
        loadNow(ME, AetherHistory.KEPT + 1, EDITED);
        load(ME, 1, EDITED);
        load(ME, 3, EDITED);
        assertEquals(AetherHistory.KEPT + 1, asked.size());
        answer("again", false);
        loadNow(ME, 2, EDITED);
        assertEquals(AetherHistory.KEPT + 2, asked.size());
    }

    @Test
    public void accountsDoNotMix() {
        answer("mine", false);
        loadNow(ME, 5, EDITED);
        answer("other", false);
        loadNow(OTHER_ME, 5, EDITED);
        assertEquals("other", last().value.versions.get(0).text);
        assertEquals(List.of("1:7:5", "2:7:5"), asked);
        history.onLogout(ME);
        load(OTHER_ME, 5, EDITED);
        assertEquals("other", last().value.versions.get(0).text);
        assertEquals(2, asked.size());
        answer("new", false);
        loadNow(ME, 5, EDITED);
        assertEquals("new", last().value.versions.get(0).text);
    }

    /** The answer may still be on its way when the account logs out. */
    @Test
    public void aLogoutDropsWhatIsOnItsWay() {
        answer("a", false);
        load(ME, 5, EDITED);
        background.runAll();
        history.onLogout(ME);
        ui.runAll();
        assertTrue(answers.isEmpty());
        answer("b", false);
        loadNow(ME, 5, EDITED);
        assertEquals("b", last().value.versions.get(0).text);
    }

    @Test
    public void isOfferedForEditedMessages() {
        assertTrue(AetherHistory.isOffered(true, false, false, EDITED, false));
        assertFalse(AetherHistory.isOffered(true, false, false, 0, false));
        // Telegram hides the edit, as for a reaction
        assertFalse(AetherHistory.isOffered(true, false, false, EDITED, true));
        assertTrue(AetherHistory.isOffered(true, true, true, 0, false));
        assertFalse(AetherHistory.isOffered(true, true, false, 0, false));
        assertFalse(AetherHistory.isOffered(false, false, true, EDITED, false));
    }
}
