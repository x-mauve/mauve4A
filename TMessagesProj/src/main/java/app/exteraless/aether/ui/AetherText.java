package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.TypefaceSpan;

import java.text.NumberFormat;
import java.util.Locale;

import app.exteraless.aether.AetherLimits;

/** Numbers, dates and names of an account in words. */
final class AetherText {

    /** In seconds. From here on a day and a month could also be of the next year. */
    private static final long FAR = 300 * 24 * 60 * 60;

    private AetherText() {
    }

    static String number(long number) {
        return number(number, LocaleController.getInstance().getCurrentLocale());
    }

    static String number(long number, Locale locale) {
        return NumberFormat.getIntegerInstance(locale != null ? locale : Locale.getDefault()).format(number);
    }

    /** @param time in seconds */
    static String memberSince(long time) {
        return formatString(R.string.OEAetherMemberSince, LocaleController.getInstance().getChatFullDate().format(time * 1000));
    }

    /** @param until in seconds, 0 for a plan without an end */
    static String planEnd(long until) {
        if (until == 0) {
            return getString(R.string.OEAetherPlan);
        }
        LocaleController locale = LocaleController.getInstance();
        boolean far = until - System.currentTimeMillis() / 1000 > FAR;
        return formatString(R.string.OEAetherPlanUntil, (far ? locale.getChatFullDate() : locale.getChatDate()).format(until * 1000));
    }

    /** Null for a key without a name. */
    static String limit(String key) {
        switch (key) {
            case AetherLimits.MESSAGES:
                return getString(R.string.OEAetherLimitMessages);
            case AetherLimits.CHATS:
                return getString(R.string.OEAetherLimitChats);
            case AetherLimits.VAULT_ENTRIES:
                return getString(R.string.OEAetherLimitVault);
            case AetherLimits.ACTIONS:
                return getString(R.string.OEAetherLimitActions);
            case AetherLimits.SEARCHES:
                return getString(R.string.OEAetherLimitSearches);
            case AetherLimits.EXPORTS:
                return getString(R.string.OEAetherLimitExports);
            case AetherLimits.PORTRAITS:
                return getString(R.string.OEAetherLimitPortraits);
            case AetherLimits.SEARCH_FILTERS:
                return getString(R.string.OEAetherLimitFilters);
            case AetherLimits.EXPORT_MESSAGES:
                return getString(R.string.OEAetherLimitExportMessages);
            case AetherLimits.HISTORY_VERSIONS:
                return getString(R.string.OEAetherLimitHistory);
            case AetherLimits.APPLICATIONS:
                return getString(R.string.OEAetherLimitApps);
            default:
                return null;
        }
    }

    static String section(AetherLimits.Section section) {
        switch (section) {
            case ARCHIVE:
                return getString(R.string.OEAetherLimitsArchive);
            case DAY:
                return getString(R.string.OEAetherLimitsDay);
            case WEEK:
                return getString(R.string.OEAetherLimitsWeek);
            default:
                return getString(R.string.OEAetherLimitsAtOnce);
        }
    }

    /** What is used stands out from the limit, or the limit alone does. */
    static CharSequence value(AetherLimits.Row row, boolean bold, Theme.ResourcesProvider resourcesProvider) {
        String main;
        String text;
        if (row.isCounted()) {
            main = number(row.used);
            text = row.isUnlimited() ? main : formatString(R.string.OEAetherUsedOf, main, number(row.limit));
        } else {
            main = text = row.isUnlimited() ? getString(R.string.OEAetherUnlimited)
                    : AetherLimits.HISTORY_VERSIONS.equals(row.key)
                    ? formatPluralString("OEAetherVersions", (int) Math.min(Integer.MAX_VALUE, row.limit)) : number(row.limit);
        }
        SpannableStringBuilder value = new SpannableStringBuilder(text);
        int start = text.indexOf(main);
        if (start >= 0) {
            value.setSpan(new ForegroundColorSpan(Theme.getColor(Theme.key_windowBackgroundWhiteValueText, resourcesProvider)),
                    start, start + main.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (bold) {
                value.setSpan(new TypefaceSpan(AndroidUtilities.bold()), start, start + main.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return value;
    }
}
