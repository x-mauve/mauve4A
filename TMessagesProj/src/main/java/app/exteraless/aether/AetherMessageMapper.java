package app.exteraless.aether;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Turns a message of the server into one that Telegram's chat can draw. */
public final class AetherMessageMapper {

    private static final int FLAG_OUT = 1 << 1;
    private static final int FLAG_REPLY_TO_MESSAGE = 1 << 4;
    private static final int FLAG_FORWARD_FROM_ID = 1;
    private static final int FLAG_FORWARD_FROM_NAME = 1 << 5;

    /** Bot API adds this to the ids of channels, so that they don't meet those of groups. */
    private static final long CHANNEL_ID_SHIFT = 1_000_000_000_000L;

    private AetherMessageMapper() {
    }

    /** @param label the localized name of an attachment type */
    static TLRPC.TL_message map(AetherMessage message, Function<String, String> label) {
        TLRPC.TL_message result = new TLRPC.TL_message();
        result.ayuDeleted = true;
        result.id = message.messageId;
        result.dialog_id = message.peer;
        result.peer_id = peer(message.peer);
        if (message.from != 0) {
            result.from_id = peer(message.from);
            result.flags |= TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
        }
        if (message.out) {
            result.out = true;
            result.flags |= FLAG_OUT;
        }
        result.date = (int) message.date;
        if (message.editDate != 0) {
            result.edit_date = (int) message.editDate;
            result.flags |= TLRPC.MESSAGE_FLAG_EDITED;
        }
        if (message.replyToMessageId != 0) {
            TLRPC.TL_messageReplyHeader reply = new TLRPC.TL_messageReplyHeader();
            reply.reply_to_msg_id = message.replyToMessageId;
            reply.flags |= FLAG_REPLY_TO_MESSAGE;
            result.reply_to = reply;
            result.flags |= TLRPC.MESSAGE_FLAG_REPLY;
        }
        if (message.forward != null) {
            result.fwd_from = forward(message.forward);
            result.flags |= TLRPC.MESSAGE_FLAG_FWD;
        }
        // There is no file. The album isn't kept either: a group of texts has no layout
        result.media = new TLRPC.TL_messageMediaEmpty();
        fillText(result, message.text, message.entities, message.mediaType, label);
        return result;
    }

    /** Only the text and its entities. */
    public static TLRPC.TL_message map(AetherMessage.Version version) {
        return map(version, AetherMessageMapper::label);
    }

    static TLRPC.TL_message map(AetherMessage.Version version, Function<String, String> label) {
        TLRPC.TL_message result = new TLRPC.TL_message();
        fillText(result, version.text, version.entities, version.mediaType, label);
        return result;
    }

    private static void fillText(TLRPC.TL_message result, String text, List<AetherMessage.Entity> entities, String mediaType,
                                 Function<String, String> label) {
        if (mediaType == null) {
            result.message = text;
            result.entities = entities(entities, 0);
        } else {
            String attachment = label.apply(mediaType);
            String before = text.isEmpty() ? attachment : attachment + "\n";
            result.message = before + text;
            TLRPC.TL_messageEntityItalic italic = new TLRPC.TL_messageEntityItalic();
            italic.length = attachment.length();
            result.entities = entities(entities, before.length());
            result.entities.add(0, italic);
        }
        if (!result.entities.isEmpty()) {
            result.flags |= TLRPC.MESSAGE_FLAG_HAS_ENTITIES;
        }
    }

    /** Leaves out what this version can't draw. */
    static ArrayList<TLRPC.MessageEntity> entities(List<AetherMessage.Entity> entities, int shift) {
        ArrayList<TLRPC.MessageEntity> result = new ArrayList<>(entities.size() + 1);
        for (AetherMessage.Entity entity : entities) {
            TLRPC.MessageEntity mapped = entity(entity);
            if (mapped != null) {
                mapped.offset = entity.offset + shift;
                mapped.length = entity.length;
                result.add(mapped);
            }
        }
        return result;
    }

    private static TLRPC.MessageEntity entity(AetherMessage.Entity entity) {
        switch (entity.type) {
            case "mention":
                return new TLRPC.TL_messageEntityMention();
            case "hashtag":
                return new TLRPC.TL_messageEntityHashtag();
            case "cashtag":
                return new TLRPC.TL_messageEntityCashtag();
            case "bot_command":
                return new TLRPC.TL_messageEntityBotCommand();
            case "url":
                return new TLRPC.TL_messageEntityUrl();
            case "email":
                return new TLRPC.TL_messageEntityEmail();
            case "phone_number":
                return new TLRPC.TL_messageEntityPhone();
            case "bold":
                return new TLRPC.TL_messageEntityBold();
            case "italic":
                return new TLRPC.TL_messageEntityItalic();
            case "underline":
                return new TLRPC.TL_messageEntityUnderline();
            case "strikethrough":
                return new TLRPC.TL_messageEntityStrike();
            case "spoiler":
                return new TLRPC.TL_messageEntitySpoiler();
            case "code":
                return new TLRPC.TL_messageEntityCode();
            case "blockquote":
                return new TLRPC.TL_messageEntityBlockquote();
            case "expandable_blockquote": {
                TLRPC.TL_messageEntityBlockquote quote = new TLRPC.TL_messageEntityBlockquote();
                quote.collapsed = true;
                return quote;
            }
            case "pre": {
                TLRPC.TL_messageEntityPre pre = new TLRPC.TL_messageEntityPre();
                pre.language = entity.language != null ? entity.language : "";
                return pre;
            }
            case "text_link": {
                if (entity.url == null) {
                    return null;
                }
                TLRPC.TL_messageEntityTextUrl link = new TLRPC.TL_messageEntityTextUrl();
                link.url = entity.url;
                return link;
            }
            case "text_mention": {
                TLRPC.TL_messageEntityMentionName mention = new TLRPC.TL_messageEntityMentionName();
                mention.user_id = entity.userId;
                return mention;
            }
            case "custom_emoji":
                return customEmoji(entity.customEmojiId);
            default:
                return null;
        }
    }

    private static TLRPC.MessageEntity customEmoji(String id) {
        try {
            TLRPC.TL_messageEntityCustomEmoji emoji = new TLRPC.TL_messageEntityCustomEmoji();
            emoji.document_id = Long.parseLong(id);
            return emoji;
        } catch (NumberFormatException e) {
            // The text has a usual emoji in this place
            return null;
        }
    }

    private static TLRPC.MessageFwdHeader forward(AetherMessage.Forward forward) {
        TLRPC.TL_messageFwdHeader header = new TLRPC.TL_messageFwdHeader();
        if (forward.fromId != 0) {
            header.from_id = peer(forward.fromId);
            header.flags |= FLAG_FORWARD_FROM_ID;
        }
        // Next to an id it is what the chat shows when it doesn't know the sender
        if (forward.fromName != null && !forward.fromName.isEmpty()) {
            header.from_name = forward.fromName;
            header.flags |= FLAG_FORWARD_FROM_NAME;
        }
        header.date = (int) forward.date;
        return header;
    }

    /** @param id as in Bot API */
    private static TLRPC.Peer peer(long id) {
        if (id > 0) {
            TLRPC.TL_peerUser user = new TLRPC.TL_peerUser();
            user.user_id = id;
            return user;
        }
        if (id < -CHANNEL_ID_SHIFT) {
            TLRPC.TL_peerChannel channel = new TLRPC.TL_peerChannel();
            channel.channel_id = -id - CHANNEL_ID_SHIFT;
            return channel;
        }
        TLRPC.TL_peerChat chat = new TLRPC.TL_peerChat();
        chat.chat_id = -id;
        return chat;
    }

    static String label(String mediaType) {
        return LocaleController.getString(labelResource(mediaType));
    }

    static int labelResource(String mediaType) {
        switch (mediaType) {
            case "photo":
                return R.string.AttachPhoto;
            case "video":
                return R.string.AttachVideo;
            case "audio":
                return R.string.AttachMusic;
            case "animation":
                return R.string.AttachGif;
            case "document":
                return R.string.AttachDocument;
            case "voice":
                return R.string.AttachAudio;
            case "video_note":
                return R.string.AttachRound;
            case "sticker":
                return R.string.AttachSticker;
            default:
                return R.string.OEAetherAttachment;
        }
    }
}
