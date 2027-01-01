package app.exteraless.keyring;

import org.telegram.tgnet.TLRPC;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;

/** What a message of the Aether bot says about itself in a hidden link. */
public record KeyringMark(boolean asks, Last last) {

    public enum Last { NONE, OK, BAD }

    public static final KeyringMark NONE = new KeyringMark(false, Last.NONE);

    /** The scheme and the host of the contract with Aether. */
    private static final String LINK = "tg://keyring";
    private static final String VERSION = "1";
    private static final char HIDDEN = '\u200b';

    /** {@link #NONE} for anything that isn't a mark. */
    static KeyringMark parse(String url) {
        if (url == null || !url.startsWith(LINK + '?') || url.indexOf('#') >= 0) {
            return NONE;
        }
        Map<String, String> fields = new HashMap<>();
        for (String field : url.substring(LINK.length() + 1).split("&")) {
            int equals = field.indexOf('=');
            String name = decode(equals < 0 ? field : field.substring(0, equals));
            String value = decode(equals < 0 ? "" : field.substring(equals + 1));
            // Two values for one field: no telling which one is meant
            if (name == null || value == null || fields.put(name, value) != null) {
                return NONE;
            }
        }
        if (!VERSION.equals(fields.get("v"))) {
            return NONE;
        }
        String last = fields.get("last");
        return new KeyringMark("current".equals(fields.get("ask")),
                "ok".equals(last) ? Last.OK : "bad".equals(last) ? Last.BAD : Last.NONE);
    }

    /**
     * Only the bot's own words count. What it shows from the archive comes after its own text, so a
     * link in there is never the first entity at offset 0.
     */
    public static KeyringMark of(TLRPC.Message message, long botId) {
        if (message == null || botId == 0 || message.out || message.fwd_from != null || message.via_bot_id != 0
                || !isUser(message.peer_id, botId)
                // Telegram leaves the sender out in private chats
                || message.from_id != null && !isUser(message.from_id, botId)) {
            return NONE;
        }
        if (message.message == null || message.message.isEmpty() || message.message.charAt(0) != HIDDEN
                || message.entities == null || message.entities.isEmpty()) {
            return NONE;
        }
        TLRPC.MessageEntity first = message.entities.get(0);
        return first instanceof TLRPC.TL_messageEntityTextUrl && first.offset == 0 && first.length == 1
                ? parse(first.url) : NONE;
    }

    private static boolean isUser(TLRPC.Peer peer, long id) {
        return peer instanceof TLRPC.TL_peerUser && peer.user_id == id;
    }

    /** Null for a broken escape. */
    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, "UTF-8");
        } catch (IllegalArgumentException | UnsupportedEncodingException e) {
            return null;
        }
    }
}
