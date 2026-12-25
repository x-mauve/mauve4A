package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class AetherSessionsTest {

    private static final long ME = 1;
    private static final int MAUVE = 777;
    private static final int DESKTOP = 2040;
    /** The one of the person, set in the login screen. */
    private static final int CUSTOM = 4242;
    private static final Set<Integer> APPS = Set.of(MAUVE, CUSTOM);
    private static final Set<String> NONE = Collections.emptySet();

    private static TLRPC.TL_authorization session(int dateCreated, int apiId) {
        TLRPC.TL_authorization session = new TLRPC.TL_authorization();
        session.date_created = dateCreated;
        session.api_id = apiId;
        return session;
    }

    private static Set<String> refs(int dateCreated, int apiId) {
        return Collections.singleton(AetherSessionRef.of(ME, dateCreated, apiId));
    }

    @Test
    public void knowsMauveByItsApp() {
        assertTrue(AetherSessions.isMauve(session(100, MAUVE), ME, APPS, NONE));
        assertFalse(AetherSessions.isConnected(session(100, MAUVE), ME, NONE));
    }

    @Test
    public void knowsMauveByTheAppOfThePerson() {
        assertTrue(AetherSessions.isMauve(session(100, CUSTOM), ME, APPS, NONE));
    }

    /** A build with keys of its own. */
    @Test
    public void knowsMauveByItsKey() {
        assertTrue(AetherSessions.isMauve(session(100, 5), ME, APPS, refs(100, 5)));
        assertTrue(AetherSessions.isConnected(session(100, 5), ME, refs(100, 5)));
    }

    @Test
    public void otherAppsAreNotMauve() {
        assertFalse(AetherSessions.isMauve(session(100, DESKTOP), ME, APPS, NONE));
        assertFalse(AetherSessions.isMauve(session(100, DESKTOP), ME, APPS, refs(101, DESKTOP)));
    }

    @Test
    public void theFilterKeepsTheOrder() {
        TLRPC.TL_authorization mauve = session(100, MAUVE);
        TLRPC.TL_authorization desktop = session(200, DESKTOP);
        TLRPC.TL_authorization known = session(300, 5);
        List<TLObject> all = Arrays.asList(mauve, desktop, known);
        assertEquals(Arrays.asList(mauve, known), AetherSessions.onlyMauve(all, ME, APPS, refs(300, 5)));
        assertEquals(Collections.singletonList(mauve), AetherSessions.onlyMauve(all, ME, APPS, NONE));
    }

    /** The reference belongs to a session of one account. */
    @Test
    public void anotherAccountIsNotConnected() {
        assertFalse(AetherSessions.isConnected(session(100, 5), 2, refs(100, 5)));
    }

    /** Without its date every such session would have the same reference. */
    @Test
    public void aSessionWithoutADateHasNoReference() {
        assertNull(AetherSessions.refOf(session(0, 5), ME));
        assertFalse(AetherSessions.isConnected(session(0, 5), ME, refs(0, 5)));
    }

    @Test
    public void takesTheReferencesOfTheDevices() {
        AetherDevices devices = AetherDevices.parse(JsonParser.parseString("{\"limit\":5,\"devices\":["
                + "{\"device_id\":\"d1\",\"session_ref\":\"a\",\"current\":true},"
                + "{\"device_id\":\"d2\",\"session_ref\":\"\"}]}").getAsJsonObject());
        assertEquals(Collections.singleton("a"), AetherSessions.refsOf(devices, null, ME));
    }

    /** Telegram may not have told this phone its session while it connected. */
    @Test
    public void thisPhoneIsConnectedWithoutAReferenceToo() {
        TLRPC.TL_authorization current = session(100, MAUVE);
        AetherDevices devices = AetherDevices.parse(JsonParser.parseString("{\"limit\":5,\"devices\":["
                + "{\"device_id\":\"d1\",\"current\":true}]}").getAsJsonObject());
        assertTrue(AetherSessions.isConnected(current, ME, AetherSessions.refsOf(devices, current, ME)));
        AetherDevices others = AetherDevices.parse(JsonParser.parseString("{\"limit\":5,\"devices\":["
                + "{\"device_id\":\"d2\"}]}").getAsJsonObject());
        assertFalse(AetherSessions.isConnected(current, ME, AetherSessions.refsOf(others, current, ME)));
    }
}
