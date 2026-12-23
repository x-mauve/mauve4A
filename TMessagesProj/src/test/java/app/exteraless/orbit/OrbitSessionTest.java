package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import app.exteraless.FakePreferences;
import app.exteraless.orbit.OrbitHttp.Retry;
import app.exteraless.orbit.OrbitSession.Token;

public class OrbitSessionTest {

    private static final String UNAUTHORIZED = "{\"error\": {\"code\": \"unauthorized\", \"message\": \"\"}}";

    private final FakeServer server = new FakeServer();
    private final OrbitHttp http = server.http();
    private final OrbitConnections connections = new OrbitConnections(new FakePreferences());
    private long now = 1_766_311_200_000L;
    private final OrbitSession session = new OrbitSession(http, new FakePreferences(), connections, () -> now);
    private int logins;
    private final OrbitSession.Login login = oldToken -> new Token("t" + ++logins, now + TimeUnit.DAYS.toMillis(30));

    @Test
    public void sendsNothingBeforeConnecting() {
        OrbitHttp.Response response = session.send(1, http.request("/v1/backup").get(), Retry.NONE, login);
        assertEquals("not_connected", response.code);
        assertEquals(0, logins);
        assertTrue(server.requests.isEmpty());
    }

    @Test
    public void connectsOnlyWhenTheLoginWorked() {
        assertFalse(session.connect(1, oldToken -> null));
        assertFalse(connections.isConnected(1));
        assertTrue(session.connect(1, login));
        assertTrue(connections.isConnected(1));
    }

    @Test
    public void renewsSilentlyWhileConnected() {
        session.connect(1, login);
        server.answer(401, UNAUTHORIZED).answer(200, "{}");
        assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).isSuccessful());
        assertEquals(2, logins);
        assertEquals("Bearer t2", server.requests.get(1).header("Authorization"));
    }

    @Test
    public void keepsUsingTheOldTokenWhileRenewingFails() {
        session.connect(1, login);
        now += TimeUnit.DAYS.toMillis(25);
        server.answer(200, "{}");
        assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, oldToken -> null).isSuccessful());
        assertEquals("Bearer t1", server.requests.get(0).header("Authorization"));
    }

    @Test
    public void doesNotLogInAgainWhenDisconnectedMeanwhile() {
        session.connect(1, login);
        server.onRequest = () -> connections.setConnected(1, false);
        server.answer(401, UNAUTHORIZED);
        assertEquals("not_connected", session.send(1, http.request("/v1/clients/me").put(OrbitHttp.emptyBody()), Retry.NONE, login).code);
        assertEquals(1, logins);
    }

    @Test
    public void loggingOutDuringALoginConnectsNothing() {
        server.answer(204, "");
        assertFalse(session.connect(1, oldToken -> {
            session.forget(1);
            return login.login(oldToken);
        }));
        assertFalse(connections.isConnected(1));
        assertEquals(0, session.expiresAt(1));
        // Nobody else knows this token, so it is revoked right away
        assertEquals("/v1/auth/session", server.requests.get(0).url().encodedPath());
        assertEquals("Bearer t1", server.requests.get(0).header("Authorization"));
    }

    @Test
    public void hidesTheMarkBeforeRevokingTheToken() {
        session.connect(1, login);
        server.answer(204, "").answer(204, "");
        assertTrue(session.disconnect(1, login));
        assertEquals("/v1/clients/me", server.requests.get(0).url().encodedPath());
        assertEquals("/v1/auth/session", server.requests.get(1).url().encodedPath());
        assertFalse(connections.isConnected(1));
        assertEquals(0, session.expiresAt(1));
    }

    @Test
    public void staysConnectedWhenOrbitDoesNotAnswer() {
        session.connect(1, login);
        server.answer(500, "{}");
        assertFalse(session.disconnect(1, login));
        server.answer(204, "").answer(500, "{}");
        assertFalse(session.disconnect(1, login));
        assertTrue(connections.isConnected(1));
    }

    @Test
    public void anAlreadyDeadTokenCountsAsRevoked() {
        session.connect(1, login);
        server.answer(204, "").answer(401, UNAUTHORIZED);
        assertTrue(session.disconnect(1, login));
    }

    @Test
    public void connectingAgainClearsARefusal() {
        refuse();
        assertTrue(session.connect(1, login));
        server.answer(200, "{}");
        assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).isSuccessful());
    }

    @Test
    public void tryingAgainClearsARefusal() {
        refuse();
        session.tryAgain(1);
        server.answer(200, "{}");
        assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).isSuccessful());
    }

    @Test
    public void aRefusalDoesNotBlockDisconnecting() {
        refuse();
        server.answer(204, "").answer(204, "");
        assertTrue(session.disconnect(1, login));
    }

    private void refuse() {
        session.connect(1, login);
        server.answer(401, UNAUTHORIZED).answer(401, UNAUTHORIZED);
        session.send(1, http.request("/v1/backup").get(), Retry.NONE, login);
        assertEquals("login_failed", session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).code);
    }
}
