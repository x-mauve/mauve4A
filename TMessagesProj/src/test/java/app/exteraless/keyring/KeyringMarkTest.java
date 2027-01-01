package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import java.util.function.Consumer;

import app.exteraless.keyring.KeyringMark.Last;

public class KeyringMarkTest {

    private static final long BOT = 7_000_000_000L;
    private static final String ASKS = "tg://keyring?v=1&ask=current";

    @Test
    public void readsEveryScreenOfTheBot() {
        assertEquals(new KeyringMark(true, Last.NONE), KeyringMark.parse(ASKS));
        assertEquals(new KeyringMark(true, Last.BAD), KeyringMark.parse("tg://keyring?v=1&ask=current&last=bad"));
        assertEquals(new KeyringMark(false, Last.BAD), KeyringMark.parse("tg://keyring?v=1&last=bad"));
        assertEquals(new KeyringMark(false, Last.OK), KeyringMark.parse("tg://keyring?v=1&last=ok"));
        assertEquals(KeyringMark.NONE, KeyringMark.parse("tg://keyring?v=1"));
    }

    @Test
    public void ignoresUnknownFieldsAndValues() {
        assertEquals(new KeyringMark(true, Last.NONE), KeyringMark.parse("tg://keyring?v=1&ask=current&slot=7"));
        assertEquals(new KeyringMark(true, Last.NONE), KeyringMark.parse("tg://keyring?v=1&ask=current&slot"));
        assertEquals(new KeyringMark(false, Last.OK), KeyringMark.parse("tg://keyring?v=1&ask=new&last=ok"));
        assertEquals(new KeyringMark(false, Last.NONE), KeyringMark.parse("tg://keyring?v=1&ask=Current"));
        assertEquals(new KeyringMark(true, Last.NONE), KeyringMark.parse("tg://keyring?v=1&ask=current&last=maybe"));
    }

    @Test
    public void ignoresAnotherVersion() {
        for (String url : new String[]{"tg://keyring?v=2&ask=current", "tg://keyring?ask=current",
                "tg://keyring?v=&ask=current", "tg://keyring?v=01&ask=current"}) {
            assertEquals(url, KeyringMark.NONE, KeyringMark.parse(url));
        }
    }

    @Test
    public void ignoresOtherLinks() {
        for (String url : new String[]{null, "", "tg://keyring", "tg://resolve?domain=keyring&v=1&ask=current",
                "https://keyring/?v=1&ask=current", "tg://keyrings?v=1&ask=current",
                "tg://keyring.evil?v=1&ask=current", "tg://keyring@evil?v=1&ask=current",
                "tg://evil@keyring?v=1&ask=current", "tg://keyring/evil?v=1&ask=current",
                "tg://keyring#?v=1&ask=current", " " + ASKS,
                ASKS + "&slot=%zz", ASKS + "&slot=%", ASKS + "#last=bad"}) {
            assertEquals(url, KeyringMark.NONE, KeyringMark.parse(url));
        }
    }

    @Test
    public void theOrderOfFieldsDoesntMatter() {
        assertEquals(new KeyringMark(true, Last.BAD), KeyringMark.parse("tg://keyring?last=bad&ask=current&v=1"));
    }

    @Test
    public void aRepeatedFieldIsNoMark() {
        for (String url : new String[]{ASKS + "&ask=current", ASKS + "&ask=new", ASKS + "&v=2",
                "tg://keyring?v=1&last=ok&last=bad", ASKS + "&%61sk=new", ASKS + "&slot=1&slot=2"}) {
            assertEquals(url, KeyringMark.NONE, KeyringMark.parse(url));
        }
    }

    @Test
    public void readsTheMarkOfTheBot() {
        assertEquals(new KeyringMark(true, Last.NONE), KeyringMark.of(message(), BOT));
        // Telegram leaves the sender out in private chats
        assertEquals(new KeyringMark(true, Last.NONE), of(message -> message.from_id = null));
        assertEquals(new KeyringMark(true, Last.NONE), of(message -> message.entities.add(new TLRPC.TL_messageEntityBold())));
    }

    @Test
    public void ignoresMessagesOfOthers() {
        assertNone(message -> message.from_id = user(5));
        assertNone(message -> message.peer_id = user(5));
        assertNone(message -> {
            message.from_id = null;
            message.peer_id = user(5);
        });
        assertNone(message -> {
            TLRPC.TL_peerChannel channel = new TLRPC.TL_peerChannel();
            channel.channel_id = BOT;
            message.peer_id = channel;
        });
        assertNone(message -> message.peer_id = null);
        assertNone(message -> message.out = true);
        assertNone(message -> message.fwd_from = new TLRPC.TL_messageFwdHeader());
        assertNone(message -> message.via_bot_id = 5);
        assertNone(message -> message.via_bot_id = BOT);
        assertEquals(KeyringMark.NONE, KeyringMark.of(null, BOT));
        assertEquals(KeyringMark.NONE, KeyringMark.of(message(), 0));
    }

    @Test
    public void ignoresLinksInOtherPlaces() {
        assertNone(message -> message.entities.get(0).offset = 1);
        assertNone(message -> message.entities.get(0).length = 2);
        assertNone(message -> message.message = "Enter the phrase");
        assertNone(message -> message.message = " \u200bEnter the phrase");
        assertNone(message -> message.message = "");
        assertNone(message -> message.message = null);
        assertNone(message -> message.entities.clear());
        assertNone(message -> message.entities = null);
        assertNone(message -> message.entities.get(0).url = null);
        assertNone(message -> {
            TLRPC.TL_messageEntityBold bold = new TLRPC.TL_messageEntityBold();
            bold.length = 1;
            message.entities.add(0, bold);
        });
        assertNone(message -> {
            TLRPC.TL_messageEntityUrl plain = new TLRPC.TL_messageEntityUrl();
            plain.length = 1;
            plain.url = ASKS;
            message.entities.set(0, plain);
        });
    }

    private static void assertNone(Consumer<TLRPC.Message> change) {
        assertEquals(KeyringMark.NONE, of(change));
    }

    private static KeyringMark of(Consumer<TLRPC.Message> change) {
        TLRPC.Message message = message();
        change.accept(message);
        return KeyringMark.of(message, BOT);
    }

    private static TLRPC.Message message() {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.peer_id = user(BOT);
        message.from_id = user(BOT);
        message.message = "\u200bEnter the phrase";
        TLRPC.TL_messageEntityTextUrl link = new TLRPC.TL_messageEntityTextUrl();
        link.offset = 0;
        link.length = 1;
        link.url = ASKS;
        message.entities.add(link);
        return message;
    }

    private static TLRPC.Peer user(long id) {
        TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
        peer.user_id = id;
        return peer;
    }
}
