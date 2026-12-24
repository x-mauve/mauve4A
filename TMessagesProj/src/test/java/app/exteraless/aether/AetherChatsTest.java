package app.exteraless.aether;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

public class AetherChatsTest {

    private static final long ME = 1;

    @Test
    public void worksInChatsWithPeopleAndBots() {
        assertTrue(AetherChats.isSupported(7, ME));
        assertTrue(AetherChats.isSupported(7_000_000_000L, ME));
    }

    @Test
    public void staysOutOfGroupsAndChannels() {
        assertFalse(AetherChats.isSupported(-42, ME));
        assertFalse(AetherChats.isSupported(-1234567890L, ME));
    }

    @Test
    public void staysOutOfSecretChats() {
        assertFalse(AetherChats.isSupported(DialogObject.makeEncryptedDialogId(5), ME));
    }

    @Test
    public void staysOutOfSavedMessages() {
        assertFalse(AetherChats.isSupported(ME, ME));
    }

    @Test
    public void staysOutOfServiceChats() {
        assertFalse(AetherChats.isSupported(777000, ME));
        assertFalse(AetherChats.isSupported(42777, ME));
        assertFalse(AetherChats.isSupported(708513, ME));
        assertFalse(AetherChats.isSupported(UserObject.REPLY_BOT, ME));
        assertFalse(AetherChats.isSupported(UserObject.VERIFY, ME));
    }

    @Test
    public void needsAChatAndAnAccount() {
        assertFalse(AetherChats.isSupported(0, ME));
        assertFalse(AetherChats.isSupported(7, 0));
    }

    private static TLRPC.TL_message message(TLRPC.MessageMedia media) {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.id = 5;
        message.media = media;
        return message;
    }

    @Test
    public void holdsTextsAndFiles() {
        assertTrue(AetherChats.canHold(message(null)));
        assertTrue(AetherChats.canHold(message(new TLRPC.TL_messageMediaPhoto())));
        assertTrue(AetherChats.canHold(message(new TLRPC.TL_messageMediaDocument())));
    }

    @Test
    public void doesNotHoldSelfDestructingMedia() {
        TLRPC.MessageMedia timer = new TLRPC.TL_messageMediaPhoto();
        timer.ttl_seconds = 10;
        TLRPC.MessageMedia once = new TLRPC.TL_messageMediaDocument();
        once.ttl_seconds = 0x7FFFFFFF;
        assertFalse(AetherChats.canHold(message(timer)));
        assertFalse(AetherChats.canHold(message(once)));

        TLRPC.TL_message secret = message(null);
        secret.ttl = 10;
        assertFalse(AetherChats.canHold(secret));
    }

    @Test
    public void doesNotHoldWhatHasNoContent() {
        TLRPC.TL_message service = message(null);
        service.action = new TLRPC.TL_messageActionPinMessage();
        assertFalse(AetherChats.canHold(service));

        TLRPC.TL_message sending = message(null);
        sending.id = -5;
        assertFalse(AetherChats.canHold(sending));

        TLRPC.Message empty = new TLRPC.TL_messageEmpty();
        empty.id = 5;
        assertFalse(AetherChats.canHold(empty));
    }

    @Test
    public void aChatOpenedTwiceStaysOpenUntilBothAreClosed() {
        AetherChats.setOpen(3, 7, true);
        AetherChats.setOpen(3, 7, true);
        AetherChats.setOpen(3, 7, false);
        assertTrue(AetherChats.isOpen(3, 7));
        assertFalse(AetherChats.isOpen(3, 8));
        assertFalse(AetherChats.isOpen(2, 7));
        AetherChats.setOpen(3, 7, false);
        assertFalse(AetherChats.isOpen(3, 7));
    }

    @Test
    public void aMessageNeedsATextOrAnAttachment() {
        AetherMessage message = new AetherMessage();
        assertTrue(message.isEmpty());
        message.mediaType = "photo";
        assertFalse(message.isEmpty());
        message.mediaType = null;
        message.text = "hi";
        assertFalse(message.isEmpty());
    }

    /** A message held on the screen may not have come from the server yet. */
    @Test
    public void aDeletedMessageHasTheHistoryTheServerKnows() {
        AetherMessage known = new AetherMessage();
        assertFalse(AetherChats.hasHistory(known, 1764633600, false));
        known.hasHistory = true;
        assertTrue(AetherChats.hasHistory(known, 0, false));
        assertTrue(AetherChats.hasHistory(null, 1764633600, false));
        assertFalse(AetherChats.hasHistory(null, 1764633600, true));
        assertFalse(AetherChats.hasHistory(null, 0, false));
    }
}
