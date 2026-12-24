package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.text.TextUtils;

import org.telegram.messenger.R;

import java.util.Calendar;
import java.util.TimeZone;

import app.exteraless.aether.AetherDevice;

/** Texts of the screen that asks to revoke a device. */
final class AetherDevicesText {

    private static final int[] IN_WORDS = {
            R.string.OEAetherDevices1, R.string.OEAetherDevices2, R.string.OEAetherDevices3,
            R.string.OEAetherDevices4, R.string.OEAetherDevices5, R.string.OEAetherDevices6,
            R.string.OEAetherDevices7, R.string.OEAetherDevices8, R.string.OEAetherDevices9
    };

    private AetherDevicesText() {
    }

    /** @param limit how many devices an account may have */
    static String title(int limit) {
        int inWords = titleInWords(limit);
        return inWords != 0 ? getString(inWords) : formatPluralString("OEAetherDevices", limit);
    }

    /** 0 when the number is written in digits. */
    static int titleInWords(int limit) {
        return limit >= 1 && limit <= IN_WORDS.length ? IN_WORDS[limit - 1] : 0;
    }

    static String describe(AetherDevice device) {
        String client = TextUtils.isEmpty(device.clientVersion) ? "mauve" : "mauve " + device.clientVersion;
        int days = daysAgo(device.seenAt, System.currentTimeMillis() / 1000, TimeZone.getDefault());
        if (days == 0) {
            return formatString(R.string.OEAetherSeenToday, client);
        }
        return days == 1 ? formatString(R.string.OEAetherSeenYesterday, client) : formatPluralString("OEAetherSeen", days, client);
    }

    /** Whole days of the calendar between two times in seconds. A time ahead of this phone's clock is today. */
    static int daysAgo(long seenAt, long now, TimeZone zone) {
        return (int) Math.max(0, day(now, zone) - day(seenAt, zone));
    }

    private static long day(long time, TimeZone zone) {
        Calendar calendar = Calendar.getInstance(zone);
        calendar.setTimeInMillis(time * 1000);
        long local = time * 1000 + calendar.get(Calendar.ZONE_OFFSET) + calendar.get(Calendar.DST_OFFSET);
        return Math.floorDiv(local, 24L * 60 * 60 * 1000);
    }
}
