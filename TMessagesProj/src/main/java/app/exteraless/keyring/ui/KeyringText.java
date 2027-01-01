package app.exteraless.keyring.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/** When something happened, in the words of the app. */
final class KeyringText {

    /** The texts and date formats of the app, handed in so that the rules work without Android. */
    interface Formats {
        String today();

        String yesterday();

        String date(long time);

        String fullDate(long time);

        /** With seconds. */
        String time(long time);

        String todayAt(String time);

        String yesterdayAt(String time);

        String dateAt(String date, String time);
    }

    private enum Age { TODAY, YESTERDAY, THIS_YEAR, OLDER }

    private KeyringText() {
    }

    /** The title of a day in the history. */
    static String day(long time, long now, TimeZone zone, Formats formats) {
        switch (age(time, now, zone)) {
            case TODAY:
                return formats.today();
            case YESTERDAY:
                return formats.yesterday();
            case THIS_YEAR:
                return formats.date(time);
            default:
                return formats.fullDate(time);
        }
    }

    /** As in "today at 18:20:41". */
    static String when(long time, long now, TimeZone zone, Formats formats) {
        String clock = formats.time(time);
        switch (age(time, now, zone)) {
            case TODAY:
                return formats.todayAt(clock);
            case YESTERDAY:
                return formats.yesterdayAt(clock);
            case THIS_YEAR:
                return formats.dateAt(formats.date(time), clock);
            default:
                return formats.dateAt(formats.fullDate(time), clock);
        }
    }

    static String day(long time) {
        return day(time, System.currentTimeMillis(), TimeZone.getDefault(), app());
    }

    static String when(long time) {
        return when(time, System.currentTimeMillis(), TimeZone.getDefault(), app());
    }

    static String clock(long time) {
        return app().time(time);
    }

    private static Age age(long time, long now, TimeZone zone) {
        Calendar then = new GregorianCalendar(zone, Locale.US);
        then.setTimeInMillis(time);
        Calendar day = new GregorianCalendar(zone, Locale.US);
        day.setTimeInMillis(now);
        if (isSameDay(then, day)) {
            return Age.TODAY;
        }
        int year = day.get(Calendar.YEAR);
        day.add(Calendar.DAY_OF_YEAR, -1);
        if (isSameDay(then, day)) {
            return Age.YESTERDAY;
        }
        return then.get(Calendar.YEAR) == year ? Age.THIS_YEAR : Age.OLDER;
    }

    private static boolean isSameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private static Formats app() {
        return new Formats() {
            @Override
            public String today() {
                return getString(R.string.MessageScheduleToday);
            }

            @Override
            public String yesterday() {
                // The app only has it for the middle of a sentence
                String text = getString(R.string.Yesterday);
                return text.isEmpty() ? text : text.substring(0, 1).toUpperCase() + text.substring(1);
            }

            @Override
            public String date(long time) {
                return LocaleController.getInstance().getChatDate().format(time);
            }

            @Override
            public String fullDate(long time) {
                return LocaleController.getInstance().getChatFullDate().format(time);
            }

            @Override
            public String time(long time) {
                return LocaleController.getInstance().getFormatterDayWithSeconds().format(time);
            }

            @Override
            public String todayAt(String time) {
                return formatString(R.string.TodayAtFormattedWithToday, time);
            }

            @Override
            public String yesterdayAt(String time) {
                return formatString(R.string.YesterdayAtFormatted, time);
            }

            @Override
            public String dateAt(String date, String time) {
                return formatString(R.string.formatDateAtTime, date, time);
            }
        };
    }
}
