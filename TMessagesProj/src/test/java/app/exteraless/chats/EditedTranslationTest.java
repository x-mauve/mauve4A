package app.exteraless.chats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

public class EditedTranslationTest {

    private static TLRPC.Message message(String text, int boldLength) {
        TLRPC.Message message = new TLRPC.TL_message();
        message.message = text;
        TLRPC.TL_messageEntityBold bold = new TLRPC.TL_messageEntityBold();
        bold.length = boldLength;
        message.entities.add(bold);
        message.translatedText = new TLRPC.TL_textWithEntities();
        message.translatedToLanguage = "en";
        return message;
    }

    @Test
    public void keepsTranslationWhenOnlyReactionsChange() {
        TLRPC.Message edited = message("text", 2);
        edited.reactions = new TLRPC.TL_messageReactions();
        edited.views = 10;
        EditedTranslation.dropIfOutdated(message("text", 2), edited);
        assertNotNull(edited.translatedText);
        assertEquals("en", edited.translatedToLanguage);
    }

    @Test
    public void dropsTranslationWhenTextChanges() {
        TLRPC.Message edited = message("other", 2);
        EditedTranslation.dropIfOutdated(message("text", 2), edited);
        assertNull(edited.translatedText);
        assertNull(edited.translatedToLanguage);
    }

    @Test
    public void dropsTranslationWhenFormattingChanges() {
        TLRPC.Message edited = message("text", 3);
        EditedTranslation.dropIfOutdated(message("text", 2), edited);
        assertNull(edited.translatedText);
    }
}
