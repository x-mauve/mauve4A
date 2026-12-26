package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import org.junit.Test;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;

import app.exteraless.aether.AetherMessage.Entity;

public class AetherMessageMapperTest {

    private static AetherMessage message(String text) {
        AetherMessage message = new AetherMessage();
        message.peer = 7;
        message.from = 7;
        message.messageId = 4521;
        message.date = 1731600000;
        message.deletedAt = 1731603600;
        message.text = text;
        return message;
    }

    private static Entity entity(String type, int offset, int length) {
        Entity entity = new Entity();
        entity.type = type;
        entity.offset = offset;
        entity.length = length;
        return entity;
    }

    private static AetherMessage.Forward forward(long fromId, String fromName) {
        AetherMessage.Forward forward = new AetherMessage.Forward();
        forward.fromId = fromId;
        forward.fromName = fromName;
        forward.date = 1731500000;
        return forward;
    }

    private static TLRPC.TL_message map(AetherMessage message) {
        return AetherMessageMapper.map(message, type -> "photo".equals(type) ? "Photo" : "Attachment");
    }

    private static TLRPC.TL_messageFwdHeader mapForward(long fromId, String fromName) {
        AetherMessage message = message("text");
        message.forward = forward(fromId, fromName);
        TLRPC.TL_message mapped = map(message);
        assertEquals(TLRPC.MESSAGE_FLAG_FWD, mapped.flags & TLRPC.MESSAGE_FLAG_FWD);
        assertEquals(1731500000, mapped.fwd_from.date);
        return (TLRPC.TL_messageFwdHeader) mapped.fwd_from;
    }

    @Test
    public void fillsTheBasics() {
        AetherMessage message = message("hello");
        message.editDate = 1731600100;
        TLRPC.TL_message m = map(message);
        assertTrue(m.ayuDeleted);
        assertEquals(4521, m.id);
        assertEquals(7, m.dialog_id);
        assertEquals(7, m.peer_id.user_id);
        assertEquals(7, m.from_id.user_id);
        assertEquals(1731600000, m.date);
        assertEquals(1731600100, m.edit_date);
        assertEquals("hello", m.message);
        assertFalse(m.out);
        assertFalse(m.unread);
        assertTrue(m.media instanceof TLRPC.TL_messageMediaEmpty);
        assertEquals(TLRPC.MESSAGE_FLAG_HAS_FROM_ID | TLRPC.MESSAGE_FLAG_EDITED, m.flags);
    }

    @Test
    public void anOwnMessageGoesOut() {
        AetherMessage message = message("mine");
        message.from = 1;
        message.out = true;
        TLRPC.TL_message m = map(message);
        assertTrue(m.out);
        assertEquals(1, m.from_id.user_id);
        assertEquals(7, m.peer_id.user_id);
        assertEquals(7, m.dialog_id);
        assertEquals(TLRPC.MESSAGE_FLAG_HAS_FROM_ID | 2, m.flags);
    }

    @Test
    public void aMessageWithoutASenderHasNone() {
        AetherMessage message = message("text");
        message.from = 0;
        TLRPC.TL_message m = map(message);
        assertNull(m.from_id);
        assertEquals(0, m.flags);
    }

    @Test
    public void mapsEveryEntityOfTheContract() {
        String[] types = {"mention", "hashtag", "cashtag", "bot_command", "url", "email", "phone_number",
                "bold", "italic", "underline", "strikethrough", "spoiler", "code",
                "blockquote", "expandable_blockquote", "pre", "text_link", "text_mention", "custom_emoji"};
        Class<?>[] classes = {TLRPC.TL_messageEntityMention.class, TLRPC.TL_messageEntityHashtag.class,
                TLRPC.TL_messageEntityCashtag.class, TLRPC.TL_messageEntityBotCommand.class,
                TLRPC.TL_messageEntityUrl.class, TLRPC.TL_messageEntityEmail.class, TLRPC.TL_messageEntityPhone.class,
                TLRPC.TL_messageEntityBold.class, TLRPC.TL_messageEntityItalic.class,
                TLRPC.TL_messageEntityUnderline.class, TLRPC.TL_messageEntityStrike.class,
                TLRPC.TL_messageEntitySpoiler.class, TLRPC.TL_messageEntityCode.class,
                TLRPC.TL_messageEntityBlockquote.class, TLRPC.TL_messageEntityBlockquote.class,
                TLRPC.TL_messageEntityPre.class, TLRPC.TL_messageEntityTextUrl.class,
                TLRPC.TL_messageEntityMentionName.class, TLRPC.TL_messageEntityCustomEmoji.class};
        List<Entity> entities = new ArrayList<>();
        for (int i = 0; i < types.length; i++) {
            entities.add(entity(types[i], i, i + 1));
        }
        entities.get(15).language = "java";
        entities.get(16).url = "https://example.com";
        entities.get(17).userId = 6000000001L;
        entities.get(18).customEmojiId = "5368324170671202286";

        ArrayList<TLRPC.MessageEntity> mapped = AetherMessageMapper.entities(entities, 3);
        assertEquals(19, mapped.size());
        for (int i = 0; i < types.length; i++) {
            assertSame(types[i], classes[i], mapped.get(i).getClass());
            assertEquals(types[i], i + 3, mapped.get(i).offset);
            assertEquals(types[i], i + 1, mapped.get(i).length);
            assertEquals(types[i], "expandable_blockquote".equals(types[i]), mapped.get(i).collapsed);
        }
        assertEquals("java", mapped.get(15).language);
        assertEquals("https://example.com", mapped.get(16).url);
        assertEquals(6000000001L, ((TLRPC.TL_messageEntityMentionName) mapped.get(17)).user_id);
        assertEquals(5368324170671202286L, ((TLRPC.TL_messageEntityCustomEmoji) mapped.get(18)).document_id);
    }

    @Test
    public void skipsAnUnknownEntityAndKeepsTheText() {
        AetherMessage message = message("some text");
        message.entities = List.of(entity("something_new", 0, 4), entity("bold", 5, 4));
        TLRPC.TL_message m = map(message);
        assertEquals("some text", m.message);
        assertEquals(1, m.entities.size());
        assertTrue(m.entities.get(0) instanceof TLRPC.TL_messageEntityBold);
        assertEquals(TLRPC.MESSAGE_FLAG_HAS_ENTITIES, m.flags & TLRPC.MESSAGE_FLAG_HAS_ENTITIES);
    }

    /** Telegram's code reads these without a check. */
    @Test
    public void anEntityWithoutItsDetailDoesNotBreakTheMessage() {
        List<Entity> entities = List.of(entity("custom_emoji", 0, 1), entity("text_link", 0, 1), entity("pre", 0, 1));
        ArrayList<TLRPC.MessageEntity> mapped = AetherMessageMapper.entities(entities, 0);
        assertEquals(1, mapped.size());
        assertEquals("", mapped.get(0).language);
        Entity broken = entity("custom_emoji", 0, 1);
        broken.customEmojiId = "not a number";
        assertEquals(List.of(), AetherMessageMapper.entities(List.of(broken), 0));
    }

    @Test
    public void putsTheAttachmentBeforeTheText() {
        AetherMessage message = message("look 👀 here");
        message.mediaType = "photo";
        message.entities = List.of(entity("bold", 8, 4));
        TLRPC.TL_message m = map(message);
        assertEquals("Photo\nlook 👀 here", m.message);
        assertTrue(m.entities.get(0) instanceof TLRPC.TL_messageEntityItalic);
        assertEquals(0, m.entities.get(0).offset);
        assertEquals(5, m.entities.get(0).length);
        assertTrue(m.entities.get(1) instanceof TLRPC.TL_messageEntityBold);
        assertEquals(14, m.entities.get(1).offset);
        assertEquals("here", m.message.substring(14, 14 + m.entities.get(1).length));
    }

    /** Offsets count UTF-16 units, also those of the label. */
    @Test
    public void aLabelOutsideTheBasicPlaneShiftsByItsUnits() {
        AetherMessage message = message("👀 here");
        message.mediaType = "photo";
        message.entities = List.of(entity("bold", 3, 4));
        TLRPC.TL_message m = AetherMessageMapper.map(message, type -> "🖼 Фото");
        assertEquals(7, m.entities.get(0).length);
        assertEquals("here", m.message.substring(m.entities.get(1).offset, m.entities.get(1).offset + 4));
    }

    @Test
    public void anAttachmentAloneIsTheWholeText() {
        AetherMessage message = message("");
        message.mediaType = "photo";
        TLRPC.TL_message m = map(message);
        assertEquals("Photo", m.message);
        assertEquals(1, m.entities.size());
        assertTrue(m.entities.get(0) instanceof TLRPC.TL_messageEntityItalic);
        assertEquals(5, m.entities.get(0).length);
        assertTrue(m.media instanceof TLRPC.TL_messageMediaEmpty);
    }

    @Test
    public void linksAReply() {
        AetherMessage message = message("text");
        message.replyToMessageId = 4500;
        TLRPC.TL_message m = map(message);
        assertEquals(4500, m.reply_to.reply_to_msg_id);
        assertEquals(16, m.reply_to.flags);
        assertEquals(TLRPC.MESSAGE_FLAG_REPLY, m.flags & TLRPC.MESSAGE_FLAG_REPLY);

        TLRPC.TL_message plain = map(message("text"));
        assertNull(plain.reply_to);
        assertEquals(0, plain.flags & TLRPC.MESSAGE_FLAG_REPLY);
    }

    @Test
    public void readsAForwardFromAUserAChannelAGroupAndAHiddenOne() {
        assertEquals(5, ((TLRPC.TL_peerUser) mapForward(5, "").from_id).user_id);
        assertEquals(1234567890L, ((TLRPC.TL_peerChannel) mapForward(-1001234567890L, "").from_id).channel_id);
        assertEquals(42, ((TLRPC.TL_peerChat) mapForward(-42, "").from_id).chat_id);
        TLRPC.TL_messageFwdHeader hidden = mapForward(0, "Ann");
        assertNull(hidden.from_id);
        assertEquals("Ann", hidden.from_name);
        assertEquals(32, hidden.flags);
        assertEquals(1, mapForward(5, "").flags);
        assertNull(map(message("text")).fwd_from);
    }

    @Test
    public void ignoresTheAlbum() {
        AetherMessage message = message("text");
        message.groupedId = "123";
        TLRPC.TL_message m = map(message);
        assertEquals(0, m.grouped_id);
        assertEquals(0, m.flags & (1 << 17));
    }

    @Test
    public void namesEveryAttachment() {
        assertEquals(R.string.AttachPhoto, AetherMessageMapper.labelResource("photo"));
        assertEquals(R.string.AttachVideo, AetherMessageMapper.labelResource("video"));
        assertEquals(R.string.AttachMusic, AetherMessageMapper.labelResource("audio"));
        assertEquals(R.string.AttachGif, AetherMessageMapper.labelResource("animation"));
        assertEquals(R.string.AttachDocument, AetherMessageMapper.labelResource("document"));
        assertEquals(R.string.AttachAudio, AetherMessageMapper.labelResource("voice"));
        assertEquals(R.string.AttachRound, AetherMessageMapper.labelResource("video_note"));
        assertEquals(R.string.AttachSticker, AetherMessageMapper.labelResource("sticker"));
        assertEquals(R.string.OEAetherAttachment, AetherMessageMapper.labelResource("other"));
        assertEquals(R.string.OEAetherAttachment, AetherMessageMapper.labelResource("something_new"));
    }

    @Test
    public void storesEntitiesAsTheyCame() {
        JsonArray json = JsonParser.parseString("[{\"type\":\"bold\",\"offset\":0,\"length\":4},"
                + "{\"type\":\"pre\",\"offset\":5,\"length\":1,\"language\":\"java\"},"
                + "{\"type\":\"text_link\",\"offset\":5,\"length\":4,\"url\":\"https://example.com\"},"
                + "{\"type\":\"custom_emoji\",\"offset\":5,\"length\":3,\"custom_emoji_id\":\"5368324170671202286\"},"
                + "{\"type\":\"text_mention\",\"offset\":5,\"length\":2,\"user_id\":6000000001},"
                + "{\"type\":\"something_new\",\"offset\":1,\"length\":2}]").getAsJsonArray();
        assertEquals(json, AetherMessage.toJson(AetherMessage.parseEntities(json)));
        assertEquals("[]", AetherMessage.toJson(new ArrayList<>()).toString());
    }

    @Test
    public void mapsAVersionLikeAMessage() {
        AetherMessage.Version version = new AetherMessage.Version();
        version.text = "bold text";
        version.entities = new ArrayList<>(List.of(entity("bold", 0, 4)));
        TLRPC.TL_message mapped = AetherMessageMapper.map(version, type -> "Photo");
        assertEquals("bold text", mapped.message);
        assertEquals(1, mapped.entities.size());
        version.mediaType = "photo";
        mapped = AetherMessageMapper.map(version, type -> "Photo");
        assertEquals("Photo\nbold text", mapped.message);
        assertTrue(mapped.entities.get(0) instanceof TLRPC.TL_messageEntityItalic);
        assertEquals(5, mapped.entities.get(0).length);
        assertTrue(mapped.entities.get(1) instanceof TLRPC.TL_messageEntityBold);
        assertEquals(6, mapped.entities.get(1).offset);
    }
}
