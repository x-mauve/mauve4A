package app.exteraless.keyring.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

public class KeyringTextTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void sameDayIsToday() {
        long now = at(2026, 12, 25, 18, 20);
        assertEquals("Today", day(at(2026, 12, 25, 0, 0), now, UTC));
        assertEquals("today at 09:14:00", when(at(2026, 12, 25, 9, 14), now, UTC));
    }

    @Test
    public void theNightBeforeIsYesterday() {
        long now = at(2026, 12, 25, 0, 1);
        assertEquals("Yesterday", day(at(2026, 12, 24, 23, 59), now, UTC));
        assertEquals("yesterday at 23:59:00", when(at(2026, 12, 24, 23, 59), now, UTC));
        assertEquals("Yesterday", day(at(2026, 12, 31, 23, 59), at(2027, 1, 1, 0, 1), UTC));
    }

    @Test
    public void olderDaysHaveADate() {
        long now = at(2026, 12, 25, 12, 0);
        assertEquals("December 23", day(at(2026, 12, 23, 19, 31), now, UTC));
        assertEquals("December 23 at 19:31:00", when(at(2026, 12, 23, 19, 31), now, UTC));
    }

    @Test
    public void anotherYearShowsTheYear() {
        assertEquals("December 23, 2025", day(at(2025, 12, 23, 19, 31), at(2026, 12, 25, 12, 0), UTC));
    }

    @Test
    public void followsTheTimeZone() {
        long time = at(2026, 12, 24, 22, 0);
        long now = at(2026, 12, 25, 1, 0);
        assertEquals("Yesterday", day(time, now, UTC));
        assertEquals("Today", day(time, now, TimeZone.getTimeZone("GMT+05:00")));
    }

    private static String day(long time, long now, TimeZone zone) {
        return KeyringText.day(time, now, zone, new FakeFormats(zone));
    }

    private static String when(long time, long now, TimeZone zone) {
        return KeyringText.when(time, now, zone, new FakeFormats(zone));
    }

    private static long at(int year, int month, int day, int hour, int minute) {
        GregorianCalendar calendar = new GregorianCalendar(UTC, Locale.US);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute);
        return calendar.getTimeInMillis();
    }

    private static final class FakeFormats implements KeyringText.Formats {
        private final TimeZone zone;

        FakeFormats(TimeZone zone) {
            this.zone = zone;
        }

        @Override
        public String today() {
            return "Today";
        }

        @Override
        public String yesterday() {
            return "Yesterday";
        }

        @Override
        public String date(long time) {
            return format("MMMM d", time);
        }

        @Override
        public String fullDate(long time) {
            return format("MMMM d, yyyy", time);
        }

        @Override
        public String time(long time) {
            return format("HH:mm:ss", time);
        }

        @Override
        public String todayAt(String time) {
            return "today at " + time;
        }

        @Override
        public String yesterdayAt(String time) {
            return "yesterday at " + time;
        }

        @Override
        public String dateAt(String date, String time) {
            return date + " at " + time;
        }

        private String format(String pattern, long time) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setTimeZone(zone);
            return format.format(new Date(time));
        }
    }
}
