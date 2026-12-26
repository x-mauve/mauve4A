package app.exteraless.chats;

import org.telegram.messenger.TranslateController;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Tells a real edit from an update that only carries new reactions or views. Channels send both
 * as an edited message, and a translation must only be dropped after the first.
 */
public final class EditedTranslation {

    private EditedTranslation() {
    }

    public static void dropIfOutdated(TLRPC.Message oldMessage, TLRPC.Message message) {
        if (sameContent(oldMessage, message)) {
            return;
        }
        message.originalLanguage = null;
        message.translatedToLanguage = null;
        message.translatedText = null;
        message.translatedPoll = null;
        message.translatedRichMessage = null;
        message.translatedVoiceTranscription = null;
        message.summarizedOpen = false;
        message.summaryText = null;
        message.translatedSummaryText = null;
        message.translatedSummaryLanguage = null;
    }

    static boolean sameContent(TLRPC.Message a, TLRPC.Message b) {
        return Objects.equals(emptyIfNull(a.message), emptyIfNull(b.message))
                && sameEntities(a.entities, b.entities)
                && sameObject(a.rich_message, b.rich_message)
                && sameObject(pollText(a), pollText(b));
    }

    private static String emptyIfNull(String text) {
        return text == null ? "" : text;
    }

    private static boolean sameEntities(List<TLRPC.MessageEntity> a, List<TLRPC.MessageEntity> b) {
        final int size = a == null ? 0 : a.size();
        if (size != (b == null ? 0 : b.size())) {
            return false;
        }
        for (int i = 0; i < size; i++) {
            if (!sameObject(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static TLObject pollText(TLRPC.Message message) {
        if (!(message.media instanceof TLRPC.TL_messageMediaPoll) || ((TLRPC.TL_messageMediaPoll) message.media).poll == null) {
            return null;
        }
        return TranslateController.PollText.fromPoll((TLRPC.TL_messageMediaPoll) message.media);
    }

    private static boolean sameObject(TLObject a, TLObject b) {
        if (a == null || b == null) {
            return a == b;
        }
        return Arrays.equals(serialize(a), serialize(b));
    }

    private static byte[] serialize(TLObject object) {
        final SerializedData data = new SerializedData();
        object.serializeToStream(data);
        final byte[] bytes = data.toByteArray();
        data.cleanup();
        return bytes;
    }
}
