package app.exteraless.aether;

import okio.ByteString;

/** Names a Telegram session to Aether, so that ending the session can revoke its key. */
final class AetherSessionRef {

    private static final int LENGTH = 16;

    private AetherSessionRef() {
    }

    /**
     * Other phones have to get the same value, so it only takes what they see in the list of sessions.
     *
     * @param dateCreated when the session began, as Telegram tells it
     */
    static String of(long userId, int dateCreated, int apiId) {
        return ByteString.encodeUtf8("mauve-native|" + userId + '|' + dateCreated + '|' + apiId).sha256().hex().substring(0, LENGTH);
    }
}
