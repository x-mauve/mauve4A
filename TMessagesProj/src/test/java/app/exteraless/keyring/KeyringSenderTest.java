package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

public class KeyringSenderTest {

    private static final String TEST_PHRASE = "a phrase for tests";

    private final TLRPC.InputPeer peer = new TLRPC.TL_inputPeerUser();
    private final KeyringPhrase phrase = KeyringPhrase.of(TEST_PHRASE);

    @Test
    public void isQuiet() {
        Object message = KeyringSender.message(peer, phrase, 7);
        assertTrue(message instanceof QuietRequest);
    }

    @Test
    public void hasTheTextAndNothingElse() {
        KeyringSender.Message message = KeyringSender.message(peer, phrase, 7);
        assertEquals(TEST_PHRASE, message.message);
        assertSame(peer, message.peer);
        assertEquals(7, message.random_id);
        assertTrue(message.silent);
        assertTrue(message.no_webpage);
        assertTrue(message.entities.isEmpty());
        assertNull(message.reply_to);
        assertEquals(0, message.schedule_date);
        assertEquals(0, message.flags);
    }

    @Test
    public void onlySilentAndNoPreviewGoOut() {
        KeyringSender.Message message = KeyringSender.message(peer, phrase, 7);
        message.serializeToStream(new SerializedData());
        assertEquals(TLObject.FLAG_1 | TLObject.FLAG_5, message.flags);
    }

    @Test
    public void leavesNoTextBehind() {
        KeyringSender.Message message = KeyringSender.message(peer, phrase, 7);
        message.forget();
        assertEquals("", message.message);
    }
}
