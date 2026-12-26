package app.exteraless.chats;

import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.tl.TL_keyboard;

/** What still works in a deleted message on the screen: Telegram no longer has it to vote in, react to or press. */
public final class DeletedActions {

    private DeletedActions() {
    }

    /** Whether to ignore a tap that would ask Telegram about the message. */
    public static boolean areOff(MessageObject message) {
        return message != null && message.isAyuDeleted();
    }

    public static boolean isOff(MessageObject message, TL_keyboard.KeyboardButtonProto button) {
        return areOff(message) && !worksWithoutMessage(button != null ? button.getType() : null);
    }

    static boolean worksWithoutMessage(TL_keyboard.ButtonTypeProto type) {
        return type instanceof TL_keyboard.TL_inlineButtonTypeUrl
                || type instanceof TL_keyboard.TL_inlineButtonTypeCopy
                || type instanceof TL_keyboard.TL_inlineButtonTypeUserProfile
                || type instanceof TL_keyboard.TL_inlineButtonTypeSwitchInline;
    }
}
