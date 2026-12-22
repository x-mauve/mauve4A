package app.exteraless.orbit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.FakePreferences;

public class OrbitConnectionsTest {

    private final OrbitConnections connections = new OrbitConnections(new FakePreferences());

    @Test
    public void nobodyIsConnectedAtFirst() {
        assertFalse(connections.isConnected(1));
    }

    @Test
    public void connectsAccountsSeparately() {
        connections.setConnected(1, true);
        assertTrue(connections.isConnected(1));
        assertFalse(connections.isConnected(2));
        connections.setConnected(1, false);
        assertFalse(connections.isConnected(1));
    }

    @Test
    public void zeroIsNotAnAccount() {
        connections.setConnected(0, true);
        assertFalse(connections.isConnected(0));
    }
}
