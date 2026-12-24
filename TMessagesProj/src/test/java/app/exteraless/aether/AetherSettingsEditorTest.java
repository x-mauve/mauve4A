package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class AetherSettingsEditorTest {

    /** Runs what it was given only when the test says so. */
    private static final class ByHand extends ArrayDeque<Runnable> {
        void runAll() {
            while (!isEmpty()) {
                remove().run();
            }
        }
    }

    private static final class FakeServer implements AetherSettingsEditor.Server {
        final List<String> asked = new ArrayList<>();
        final ArrayDeque<AetherApi.Result<AetherSettings>> answers = new ArrayDeque<>();

        @Override
        public AetherApi.Result<AetherSettings> load() {
            asked.add("load");
            return answers.remove();
        }

        @Override
        public AetherApi.Result<AetherSettings> change(String field, Object value) {
            asked.add(field + "=" + value);
            return answers.remove();
        }
    }

    private final FakeServer server = new FakeServer();
    private final ByHand background = new ByHand();
    private final ByHand ui = new ByHand();
    private final List<AetherError.Kind> errors = new ArrayList<>();
    private int changes;
    private final AetherSettingsEditor editor = new AetherSettingsEditor(server, background::add, ui::add,
            new AetherSettingsEditor.Listener() {
                @Override
                public void onChanged() {
                    changes++;
                }

                @Override
                public void onError(AetherError error) {
                    errors.add(error.kind);
                }
            });

    private static AetherSettings settings(String mode, String prefix, String lockedPrefix) {
        return AetherSettings.parse(JsonParser.parseString("{\"language\":{\"value\":\"auto\",\"options\":[\"auto\",\"en\"]},"
                + "\"retention_mode\":{\"value\":\"" + mode + "\",\"options\":[\"keep\",\"rotate\"]},"
                + "\"retention_ttl_seconds\":{\"value\":0,\"options\":[0,2592000]},"
                + "\"retention_in_chat\":{\"value\":false},"
                + "\"actions_prefix\":{\"value\":\"" + prefix + "\""
                + (lockedPrefix != null ? ",\"locked\":{\"tier\":\"" + lockedPrefix + "\"}" : "") + "},"
                + "\"vault_reveal_ttl_seconds\":{\"value\":60}}").getAsJsonObject());
    }

    private void answer(String mode, String prefix) {
        server.answers.add(AetherApi.Result.success(settings(mode, prefix, null)));
    }

    private void refuse(String code) {
        FakeAether refusing = new FakeAether().answer(403, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\",\"tier\":\"pro\"}}");
        AetherApi api = new AetherApi(refusing.http(() -> 1764633600L));
        server.answers.add(AetherApi.Result.failure(api.self(new AetherHttp.Signer("d1", FakeAether.privateKey())).error));
    }

    private void failNetwork() {
        FakeAether silent = new FakeAether().fail(new java.net.SocketTimeoutException());
        AetherApi api = new AetherApi(silent.http(() -> 1764633600L));
        server.answers.add(AetherApi.Result.failure(api.self(new AetherHttp.Signer("d1", FakeAether.privateKey())).error));
    }

    /** One request and its answer. */
    private void step() {
        background.remove().run();
        ui.remove().run();
    }

    @Before
    public void load() {
        answer("keep", ",");
        editor.load();
        assertNull(editor.settings());
        step();
        assertEquals("keep", editor.settings().retentionMode.value);
        server.asked.clear();
        changes = 0;
    }

    @Test
    public void showsNothingNewBeforeTheAnswer() {
        answer("rotate", ",");
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        assertEquals("keep", editor.settings().retentionMode.value);
        assertTrue(editor.isChanging(AetherSettings.RETENTION_MODE));
        assertFalse(editor.isChanging(AetherSettings.LANGUAGE));
        assertEquals(1, changes);
        background.runAll();
        assertEquals("keep", editor.settings().retentionMode.value);
        ui.runAll();
        assertEquals("rotate", editor.settings().retentionMode.value);
        assertFalse(editor.isChanging(AetherSettings.RETENTION_MODE));
        assertEquals(2, changes);
    }

    @Test
    public void showsWhatTheServerConfirmed() {
        answer("keep", ",");
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        step();
        assertEquals("keep", editor.settings().retentionMode.value);
        assertFalse(editor.isChanging(AetherSettings.RETENTION_MODE));
        assertTrue(errors.isEmpty());
    }

    @Test
    public void sendsOneChangeAtATime() {
        answer("rotate", ",");
        answer("rotate", "/");
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        editor.change(AetherSettings.ACTIONS_PREFIX, "/");
        assertEquals(1, background.size());
        assertTrue(editor.isChanging(AetherSettings.ACTIONS_PREFIX));
        background.remove().run();
        assertTrue(background.isEmpty());
        ui.remove().run();
        assertEquals(List.of("retention_mode=rotate"), server.asked);
        assertEquals(1, background.size());
        step();
        assertEquals("/", editor.settings().actionsPrefix.value);
    }

    @Test
    public void theLastTapWins() {
        answer("keep", ".");
        answer("keep", "!");
        editor.change(AetherSettings.ACTIONS_PREFIX, ".");
        editor.change(AetherSettings.ACTIONS_PREFIX, "/");
        editor.change(AetherSettings.ACTIONS_PREFIX, "!");
        step();
        assertTrue(editor.isChanging(AetherSettings.ACTIONS_PREFIX));
        step();
        assertEquals(List.of("actions_prefix=.", "actions_prefix=!"), server.asked);
        assertEquals("!", editor.settings().actionsPrefix.value);
        assertFalse(editor.isChanging(AetherSettings.ACTIONS_PREFIX));
        assertTrue(background.isEmpty());
    }

    @Test
    public void changesOfDifferentFieldsAllGo() {
        answer("rotate", ",");
        answer("rotate", ",");
        answer("rotate", "/");
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        editor.change(AetherSettings.RETENTION_IN_CHAT, true);
        editor.change(AetherSettings.ACTIONS_PREFIX, "/");
        step();
        step();
        step();
        assertEquals(List.of("retention_mode=rotate", "retention_in_chat=true", "actions_prefix=/"), server.asked);
        assertTrue(background.isEmpty());
    }

    @Test
    public void anErrorKeepsTheOldValue() {
        failNetwork();
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        editor.change(AetherSettings.ACTIONS_PREFIX, "/");
        step();
        assertEquals(List.of(AetherError.Kind.NETWORK), errors);
        assertEquals("keep", editor.settings().retentionMode.value);
        assertFalse(editor.isChanging(AetherSettings.RETENTION_MODE));
        assertFalse(editor.isChanging(AetherSettings.ACTIONS_PREFIX));
        assertTrue(background.isEmpty());
        assertEquals(1, server.asked.size());
    }

    @Test
    public void aRefusalByThePlanReloads() {
        refuse("plan_required");
        server.answers.add(AetherApi.Result.success(settings("keep", ",", "pro")));
        editor.change(AetherSettings.ACTIONS_PREFIX, "/");
        step();
        assertEquals(List.of(AetherError.Kind.PLAN_REQUIRED), errors);
        assertNull(editor.settings().actionsPrefix.lockedTier);
        step();
        assertEquals(List.of("actions_prefix=/", "load"), server.asked);
        assertEquals("pro", editor.settings().actionsPrefix.lockedTier);
    }

    @Test
    public void aChangeWaitsForTheReload() {
        answer("keep", ",");
        answer("rotate", ",");
        editor.load();
        editor.load();
        editor.change(AetherSettings.RETENTION_MODE, "rotate");
        step();
        step();
        assertEquals(List.of("load", "retention_mode=rotate"), server.asked);
        assertEquals("rotate", editor.settings().retentionMode.value);
        assertTrue(background.isEmpty());
    }

    @Test
    public void onlyAFirstLoadThatFailsIsAnError() {
        failNetwork();
        editor.load();
        step();
        assertTrue(errors.isEmpty());
        assertEquals("keep", editor.settings().retentionMode.value);
        AetherSettingsEditor empty = new AetherSettingsEditor(server, background::add, ui::add, new AetherSettingsEditor.Listener() {
            @Override
            public void onChanged() {
            }

            @Override
            public void onError(AetherError error) {
                errors.add(error.kind);
            }
        });
        failNetwork();
        empty.load();
        step();
        assertEquals(List.of(AetherError.Kind.NETWORK), errors);
        assertNull(empty.settings());
    }
}
