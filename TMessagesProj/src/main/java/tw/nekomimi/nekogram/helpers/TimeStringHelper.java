package tw.nekomimi.nekogram.helpers;

import static org.telegram.messenger.LocaleController.getString;

import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.MetricAffectingSpan;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.ColoredImageSpan;

import java.util.Locale;
import java.util.Objects;

import tw.nekomimi.nekogram.ui.icons.IconsResources;
import xyz.nextalone.nagram.NaConfig;

public class TimeStringHelper {
    /**
     * openExtera: «изменено» иконкой вместо слова.
     * Источник один — NaConfig.useEditedIcon: на него смотрят оба экрана,
     * и NagramX-овский, и exteraGram-овский.
     */
    public static boolean useEditedIcon() {
        return NaConfig.INSTANCE.getUseEditedIcon().Bool();
    }

    private static final String THIN_SPACE = "\u2009";
    private static SpannableStringBuilder deletedSpan;
    private static Drawable deletedDrawable;
    private static ColoredImageSpan deletedImageSpan;
    public static SpannableStringBuilder editedSpan;
    public static Drawable editedDrawable;
    public static SpannableStringBuilder channelLabelSpan;
    public static Drawable channelLabelDrawable;
    public static SpannableStringBuilder translatedSpan;
    public static Drawable translatedDrawable;
    public static Drawable bookmarkDrawable;
    public static SpannableStringBuilder arrowSpan;
    public static Drawable arrowDrawable;
    public static SpannableStringBuilder forwardsSpan;
    public static Drawable forwardsDrawable;
    public ChatActivity.ThemeDelegate themeDelegate;

    public static CharSequence createBookmarkedString(MessageObject messageObject, int senderNameColor) {
        createSpan();
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder();
        spannableStringBuilder
                .append(messageObject.messageOwner.post_author != null ? " " : "")
                .append(createBookmarkSpan(senderNameColor))
                .append("  ")
                .append(LocaleController.getInstance().getFormatterDay().format((long) (messageObject.messageOwner.date) * 1000));
        return spannableStringBuilder;
    }

    /** @param markColor asked at every drawing, 0 for the color of the time */
    public static CharSequence createDeletedString(MessageObject messageObject, boolean isEdited, boolean isTranslated, boolean isBookmarked, int senderNameColor, int editDate, MarkColor markColor) {
        String editedStr = NaConfig.INSTANCE.getCustomEditedMessage().String();
        String editedStrFin = editedStr.isEmpty() ? getString(R.string.EditedMessage) : editedStr;
        String deletedStr = NaConfig.INSTANCE.getCustomDeletedMark().String();
        String deletedStrFin = deletedStr.isEmpty() ? getString(R.string.DeletedMessage) : deletedStr;
        boolean primaryEditedDate = isEdited && AppGlobalConfig.getInstance(messageObject.currentAccount).messagePrimaryEditedDate.get();

        createSpan();
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder();

        spannableStringBuilder
                .append(messageObject.messageOwner.post_author != null ? " " : "");
        if (NaConfig.INSTANCE.getUseDeletedIcon().Bool()) {
            spannableStringBuilder.append(deletedSpan).append(THIN_SPACE);
        }
        spannableStringBuilder.append(deletedStrFin);
        if (isEdited) {
            spannableStringBuilder
                    .append("  ")
                    .append(primaryEditedDate ? LocaleController.formatPmEditedDate(editDate) : (useEditedIcon() ? editedSpan : editedStrFin));
        }
        if (isTranslated) {
            spannableStringBuilder
                    .append("  ")
                    .append(createTranslatedString(messageObject, true, isBookmarked, senderNameColor));
        } else if (isBookmarked) {
            spannableStringBuilder
                    .append("  ")
                    .append(createBookmarkSpan(senderNameColor));
        }
        if (!primaryEditedDate) {
            spannableStringBuilder
                    .append("  ")
                    .append(LocaleController.getInstance().getFormatterDay().format((long) (messageObject.messageOwner.date) * 1000));
        }
        spannableStringBuilder.setSpan(new MarkSpan(markColor), 0, spannableStringBuilder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return spannableStringBuilder;
    }

    public interface MarkColor {
        /** @param paint of the time, with its color and what an animation has made of its alpha */
        int get(TextPaint paint);
    }

    /** Colors the icon too, which takes the color of its paint. A plain color span wouldn't reach it. */
    private static final class MarkSpan extends MetricAffectingSpan {

        private final MarkColor color;

        MarkSpan(MarkColor color) {
            this.color = color;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            int color = this.color.get(paint);
            if (color != 0) {
                paint.setColor(color);
            }
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint paint) {
        }
    }

    /** The icon is a little larger than the text next to it. */
    public static int deletedIconSize() {
        return Math.round(Theme.chat_timePaint.getTextSize() * 14 / 12);
    }

    public static CharSequence createEditedString(MessageObject messageObject, boolean isTranslated, int senderNameColor) {
        return createEditedString(messageObject, isTranslated, false, senderNameColor);
    }

    public static CharSequence createEditedString(MessageObject messageObject, boolean isTranslated, boolean isBookmarked, int senderNameColor) {
        return createEditedString(messageObject, isTranslated, isBookmarked, senderNameColor, messageObject.messageOwner.edit_date);
    }

    public static CharSequence createEditedString(MessageObject messageObject, boolean isTranslated, boolean isBookmarked, int senderNameColor, int editDate) {
        String editedStr = NaConfig.INSTANCE.getCustomEditedMessage().String();
        String editedStrFin = editedStr.isEmpty() ? getString(R.string.EditedMessage) : editedStr;
        boolean primaryEditedDate = AppGlobalConfig.getInstance(messageObject.currentAccount).messagePrimaryEditedDate.get();

        createSpan();
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder();

        spannableStringBuilder
                .append(messageObject.messageOwner.post_author != null ? " " : "")
                .append(primaryEditedDate ? LocaleController.formatPmEditedDate(editDate) : (useEditedIcon() ? editedSpan : editedStrFin));
        if (isTranslated) {
            spannableStringBuilder
                    .append("  ")
                    .append(createTranslatedString(messageObject, true, isBookmarked, senderNameColor));
        } else if (isBookmarked) {
            spannableStringBuilder
                    .append("  ")
                    .append(createBookmarkSpan(senderNameColor));
        }
        if (!primaryEditedDate) {
            spannableStringBuilder
                    .append("  ")
                    .append(LocaleController.getInstance().getFormatterDay().format((long) (messageObject.messageOwner.date) * 1000));
        }
        return spannableStringBuilder;
    }

    public static CharSequence createTranslatedString(MessageObject messageObject, boolean internal, int senderNameColor) {
        return createTranslatedString(messageObject, internal, false, senderNameColor);
    }

    public static CharSequence createTranslatedString(MessageObject messageObject, boolean internal, boolean isBookmarked, int senderNameColor) {
        createSpan();
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder();

        if (canShowLanguage(messageObject)) {
            spannableStringBuilder
                    .append(Locale.forLanguageTag(messageObject.messageOwner.originalLanguage).getDisplayName())
                    .append(" ")
                    .append(arrowSpan)
                    .append(" ")
                    .append(Locale.forLanguageTag(messageObject.messageOwner.translatedToLanguage).getDisplayName());
            if (isBookmarked) {
                spannableStringBuilder
                        .append("  ")
                        .append(createBookmarkSpan(senderNameColor));
            }
            spannableStringBuilder
                    .append(internal ? "" : "  ")
                    .append(internal ? "" : LocaleController.getInstance().getFormatterDay().format((long) (messageObject.messageOwner.date) * 1000));
        } else {
            spannableStringBuilder
                    .append(internal || messageObject.messageOwner.post_author == null ? "" : " ")
                    .append(translatedSpan);
            if (isBookmarked) {
                spannableStringBuilder
                        .append("  ")
                        .append(createBookmarkSpan(senderNameColor));
            }
            spannableStringBuilder
                    .append(internal ? "" : "  ")
                    .append(internal ? "" : LocaleController.getInstance().getFormatterDay().format((long) (messageObject.messageOwner.date) * 1000));
        }
        return spannableStringBuilder;
    }

    private static boolean canShowLanguage(MessageObject messageObject) {
        String fromCode = messageObject.messageOwner.originalLanguage;
        String toCode = messageObject.messageOwner.translatedToLanguage;
        if (TextUtils.isEmpty(fromCode) || TextUtils.isEmpty(toCode)) {
            return false;
        }
        if (messageObject.messageOwner.originalLanguage.equals(TranslateController.UNKNOWN_LANGUAGE)) {
            return false;
        }
        if (messageObject.messageOwner.post_author != null) {
            return false;
        }
        return MessagesController.getInstance(UserConfig.selectedAccount).getTranslateController().isManualTranslated(messageObject);
    }

    private static void createSpan() {
        if (editedDrawable == null) {
            editedDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_edit_solar_12)).mutate();
        }
        if (editedSpan == null) {
            editedSpan = new SpannableStringBuilder("\u200B");
            editedSpan.setSpan(new ColoredImageSpan(editedDrawable, true), 0, 1, 0);
        }

        if (deletedDrawable == null) {
            deletedDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.aether_deleted_24)).mutate();
        }
        if (deletedSpan == null) {
            deletedSpan = new SpannableStringBuilder("\u200B");
            deletedImageSpan = new ColoredImageSpan(deletedDrawable, true);
            deletedSpan.setSpan(deletedImageSpan, 0, 1, 0);
        }
        deletedImageSpan.setSize(deletedIconSize());

        if (translatedDrawable == null) {
            if (NaConfig.INSTANCE.getIconReplacements().Int() == IconsResources.ICON_REPLACE_SOLAR) {
                translatedDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_translate_solar_12)).mutate();
            } else {
                translatedDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_translate_12)).mutate();
            }
        }
        if (translatedSpan == null) {
            translatedSpan = new SpannableStringBuilder("\u200B");
            translatedSpan.setSpan(new ColoredImageSpan(translatedDrawable, true), 0, 1, 0);
        }

        if (bookmarkDrawable == null) {
            bookmarkDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_fave_solar_12)).mutate();
        }

        if (arrowDrawable == null) {
            arrowDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.search_arrow));
        }
        if (arrowSpan == null) {
            arrowSpan = new SpannableStringBuilder("\u200B");
            arrowSpan.setSpan(new ColoredImageSpan(arrowDrawable, true), 0, 1, 0);
        }

        if (forwardsDrawable == null) {
            forwardsDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.forwards_solar)).mutate();
        }
        if (forwardsSpan == null) {
            forwardsSpan = new SpannableStringBuilder("\u200B");
            forwardsSpan.setSpan(new ColoredImageSpan(forwardsDrawable, true), 0, 1, 0);
        }
    }

    private static SpannableStringBuilder createBookmarkSpan(int senderNameColor) {
        if (bookmarkDrawable == null) {
            bookmarkDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_fave_solar_12)).mutate();
        }
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder("\u200B");
        ColoredImageSpan imageSpan = new ColoredImageSpan(bookmarkDrawable, true);
        imageSpan.setTopOffset(-1);
        imageSpan.setOverrideColor(senderNameColor);
        spannableStringBuilder.setSpan(imageSpan, 0, 1, 0);
        return spannableStringBuilder;
    }

    public static SpannableStringBuilder getChannelLabelSpan() {
        if (channelLabelDrawable == null) {
            channelLabelDrawable = Objects.requireNonNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.channel_label_solar)).mutate();
        }
        if (channelLabelSpan == null) {
            channelLabelSpan = new SpannableStringBuilder("\u200B");
            channelLabelSpan.setSpan(new ColoredImageSpan(channelLabelDrawable, true), 0, 1, 0);
        }
        return channelLabelSpan;
    }

}
