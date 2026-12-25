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
import java.util.TimeZone;

import app.exteraless.aether.AetherApi;
import app.exteraless.aether.AetherFormat;
import app.exteraless.aether.AetherLimits;
import app.exteraless.aether.AetherOverview;
import app.exteraless.aether.AetherSyncStatus;

/** Numbers, dates and names of an account in words. */
final class AetherText {

    private static final long MINUTE = 60;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    /** From here on a day and a month could also be of the next year. */
    private static final long FAR = 300 * DAY;

    /** How a time is told: the number and the plural string of its unit. */
    static final class Duration {
        final int number;
        final String unit;

        private Duration(long number, String unit) {
            this.number = (int) Math.min(Integer.MAX_VALUE, number);
            this.unit = unit;
        }

        /** How long something has been, rounded down. Less than a minute is no minutes. */
        static Duration ago(long seconds) {
            if (seconds >= DAY) {
                return new Duration(seconds / DAY, "Days");
            }
            return seconds >= HOUR ? new Duration(seconds / HOUR, "Hours") : new Duration(Math.max(0, seconds) / MINUTE, "Minutes");
        }

        /** In the largest unit that needs no remainder. */
        static Duration of(long seconds) {
            if (seconds != 0) {
                if (seconds % DAY == 0) {
                    return new Duration(seconds / DAY, "Days");
                }
                if (seconds % HOUR == 0) {
                    return new Duration(seconds / HOUR, "Hours");
                }
                if (seconds % MINUTE == 0) {
                    return new Duration(seconds / MINUTE, "Minutes");
                }
            }
            return new Duration(seconds, "Seconds");
        }
    }

    private AetherText() {
    }

    static String number(long number) {
        return number(number, LocaleController.getInstance().getCurrentLocale());
    }

    static String number(long number, Locale locale) {
        return NumberFormat.getIntegerInstance(locale != null ? locale : Locale.getDefault()).format(number);
    }

    static String duration(long seconds) {
        Duration duration = Duration.of(seconds);
        return formatPluralString(duration.unit, duration.number);
    }

    static String syncTitle(AetherSyncStatus status) {
        switch (status.kind) {
            case FIRST:
                return getString(R.string.OEAetherSyncFirst);
            case SYNCING:
                return getString(R.string.OEAetherSyncing);
            case FRESH:
                return getString(R.string.OEAetherSynced);
            default:
                return getString(R.string.OEAetherNoAnswer);
        }
    }

    /** @param now in seconds, by the clock that the status goes by */
    static String syncSubtitle(AetherSyncStatus status, long now) {
        switch (status.kind) {
            case FIRST:
                return getString(R.string.OEAetherSyncFirstInfo);
            case SYNCING:
                return getString(R.string.OEAetherSyncingInfo);
            case FRESH:
                Duration ago = Duration.ago(now - status.lastSuccessAt);
                if ("Days".equals(ago.unit)) {
                    return lastSynced(status);
                }
                return ago.number == 0 ? getString(R.string.OEAetherSyncedNow) : formatPluralString("OEAetherSynced" + ago.unit, ago.number);
            default:
                return status.lastSuccessAt == 0 ? getString(R.string.OEAetherNeverSynced) : lastSynced(status);
        }
    }

    private static String lastSynced(AetherSyncStatus status) {
        return formatString(R.string.OEAetherLastSynced, LocaleController.formatDateTime(status.lastSuccessAt, true));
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

    /**
     * Until when a version stood in a message.
     *
     * @param time in seconds
     */
    static String until(long time) {
        boolean today = isSameDay(time, System.currentTimeMillis() / 1000, TimeZone.getDefault());
        return formatString(R.string.OEAetherHistoryUntil, today ? LocaleController.getInstance().getFormatterDay().format(time * 1000)
                : LocaleController.formatDateTime(time, false));
    }

    static boolean isSameDay(long time, long otherTime, TimeZone zone) {
        return Math.floorDiv(time + zone.getOffset(time * 1000) / 1000, DAY)
                == Math.floorDiv(otherTime + zone.getOffset(otherTime * 1000) / 1000, DAY);
    }

    /** @param overview the last known one, null for none: it names the plan */
    static String cutHistory(AetherApi.History history, AetherOverview overview) {
        return overview == null || overview.plan.tier.isEmpty() ? formatPluralString("OEAetherHistoryCutAnyPlan", history.depth)
                : formatPluralString("OEAetherHistoryCut", history.depth, AetherFormat.planName(overview.plan.tier));
    }

    /** In the language itself. A code nobody knows stays as it is. */
    static String language(String code) {
        if ("auto".equals(code)) {
            return getString(R.string.OEAetherLanguageAuto);
        }
        return languageName(code);
    }

    static String languageName(String code) {
        Locale locale = Locale.forLanguageTag(code.replace('_', '-'));
        String name = locale.getDisplayName(locale);
        return name.isEmpty() || name.equalsIgnoreCase(code) ? code : name.substring(0, 1).toUpperCase(locale) + name.substring(1);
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
