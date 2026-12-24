package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.telegram.messenger.R;

import java.util.Calendar;
import java.util.TimeZone;

public class AetherDevicesTextTest {

    private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Almaty");

    @Test
    public void writesSmallNumbersInWords() {
        assertEquals(R.string.OEAetherDevices1, AetherDevicesText.titleInWords(1));
        assertEquals(R.string.OEAetherDevices5, AetherDevicesText.titleInWords(5));
        assertEquals(R.string.OEAetherDevices9, AetherDevicesText.titleInWords(9));
        assertEquals(0, AetherDevicesText.titleInWords(10));
        assertEquals(0, AetherDevicesText.titleInWords(0));
    }

    @Test
    public void saysWhenADeviceWasSeen() {
        long now = time(24, 0, 30);
        assertEquals(0, AetherDevicesText.daysAgo(time(24, 0, 10), now, ZONE));
        // Half an hour ago, but on the other side of midnight
        assertEquals(1, AetherDevicesText.daysAgo(time(23, 23, 59), now, ZONE));
        assertEquals(1, AetherDevicesText.daysAgo(time(23, 0, 0), now, ZONE));
        assertEquals(6, AetherDevicesText.daysAgo(time(18, 12, 0), now, ZONE));
    }

    @Test
    public void aClockThatIsBehindMeansToday() {
        assertEquals(0, AetherDevicesText.daysAgo(time(25, 9, 0), time(24, 9, 0), ZONE));
    }

    /** Seconds, as the server sends them. */
    private static long time(int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(ZONE);
        calendar.clear();
        calendar.set(2026, Calendar.DECEMBER, day, hour, minute);
        return calendar.getTimeInMillis() / 1000;
    }
}
