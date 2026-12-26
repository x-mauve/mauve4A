package app.exteraless.chats;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tgnet.tl.TL_keyboard;

public class DeletedActionsTest {

    private static boolean works(TL_keyboard.ButtonTypeProto type) {
        return DeletedActions.worksWithoutMessage(type);
    }

    @Test
    public void linksAndCopyingStillWork() {
        assertTrue(works(new TL_keyboard.TL_inlineButtonTypeUrl()));
        assertTrue(works(new TL_keyboard.TL_inlineButtonTypeCopy()));
        assertTrue(works(new TL_keyboard.TL_inlineButtonTypeUserProfile()));
        assertTrue(works(new TL_keyboard.TL_inlineButtonTypeSwitchInline()));
    }

    @Test
    public void whatAsksTheBotAboutTheMessageDoesNot() {
        assertFalse(works(new TL_keyboard.TL_inlineButtonTypeCallback()));
        assertFalse(works(new TL_keyboard.TL_inlineButtonTypeGame()));
        assertFalse(works(new TL_keyboard.TL_inlineButtonTypeBuy()));
        assertFalse(works(new TL_keyboard.TL_inlineButtonTypeUrlAuth()));
        assertFalse(works(new TL_keyboard.TL_inlineButtonTypeWebView()));
        assertFalse(works(new TL_keyboard.TL_buttonTypeRequestPeer()));
        assertFalse(works(null));
    }
}
