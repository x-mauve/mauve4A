package app.exteraless.orbit;

import org.telegram.messenger.FileLog;

import okhttp3.Request;

/** {@code /v1/clients/me}: whether other mauve users see that an account runs mauve. */
public final class OrbitClientMark {

    private static final String PATH = "/v1/clients/me";

    private OrbitClientMark() {
    }

    /** Shows (and renews) or hides the mark. Blocks. */
    public static boolean send(int account, long userId, boolean show) {
        Request.Builder request = Orbit.http().request(PATH);
        if (show) {
            request.put(OrbitHttp.emptyBody());
        } else {
            request.delete();
        }
        OrbitHttp.Response response = OrbitAccounts.send(account, userId, request, OrbitHttp.Retry.BACKGROUND);
        if (!response.isSuccessful()) {
            FileLog.e("orbit: client mark failed: " + response);
        }
        return response.isSuccessful();
    }
}
