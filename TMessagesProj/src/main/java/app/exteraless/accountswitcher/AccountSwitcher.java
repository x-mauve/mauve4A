package app.exteraless.accountswitcher;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.MainTabsLayout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntToLongFunction;

import app.exteraless.appearance.AppearanceConfig;
import tw.nekomimi.nekogram.helpers.MainTabsHelper;
import tw.nekomimi.nekogram.helpers.PasscodeHelper;

/** Which accounts the switcher goes through and when it is on. */
public final class AccountSwitcher {

    private static final int MIN_ACCOUNTS = 2;

    private AccountSwitcher() {
    }

    /** Logged in accounts that a passcode doesn't hide, in the order of the long-press menu. */
    public static List<Integer> visibleAccounts() {
        final List<Integer> accounts = new ArrayList<>();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!PasscodeHelper.isAccountHidden(a) && UserConfig.getInstance(a).isClientActivated()) {
                accounts.add(a);
            }
        }
        sortByLoginTime(accounts, a -> UserConfig.getInstance(a).loginTime);
        return accounts;
    }

    static void sortByLoginTime(List<Integer> accounts, IntToLongFunction loginTime) {
        Collections.sort(accounts, (a, b) -> Long.compare(loginTime.applyAsLong(a), loginTime.applyAsLong(b)));
    }

    /** The visible accounts that are checked for the switcher. */
    public static List<Integer> accounts() {
        final Set<Long> excluded = excluded();
        final List<Integer> accounts = new ArrayList<>();
        for (int a : visibleAccounts()) {
            if (!excluded.contains(userId(a))) {
                accounts.add(a);
            }
        }
        return accounts;
    }

    public static boolean isAvailable(int currentAccount) {
        if (!AppearanceConfig.accountSwitcher()
                || !MainTabsHelper.isMainTabsHideTitleStyle()
                || !MainTabsLayout.isBottomNavigationVisible()
                || MainTabsHelper.isProfileTabHidden()) {
            return false;
        }
        final List<Integer> accounts = accounts();
        return accounts.size() >= MIN_ACCOUNTS && accounts.contains(currentAccount);
    }

    public static boolean isIncluded(int account) {
        return !excluded().contains(userId(account));
    }

    /** Returns false and changes nothing if fewer than two accounts would stay in the switcher. */
    public static boolean setIncluded(int account, boolean included) {
        final Set<Long> excluded = excluded();
        final long id = userId(account);
        if (included) {
            excluded.remove(id);
        } else {
            final List<Long> visible = new ArrayList<>();
            for (int a : visibleAccounts()) {
                visible.add(userId(a));
            }
            if (!canExclude(visible, excluded, id)) {
                return false;
            }
            excluded.add(id);
        }
        AppearanceConfig.accountSwitcherExcluded.setConfigString(formatExcluded(excluded));
        return true;
    }

    public static TLRPC.User user(int account) {
        final UserConfig config = UserConfig.getInstance(account);
        final TLRPC.User user = MessagesController.getInstance(account).getUser(config.getClientUserId());
        return user != null ? user : config.getCurrentUser();
    }

    /** The color of the account's placeholder avatar. */
    public static int color(int account) {
        final AvatarDrawable avatar = new AvatarDrawable();
        avatar.setInfo(account, user(account));
        return avatar.getColor();
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    private static Set<Long> excluded() {
        AppearanceConfig.accountSwitcher(); // loads the config
        return parseExcluded(AppearanceConfig.accountSwitcherExcluded.String());
    }

    static Set<Long> parseExcluded(String value) {
        final Set<Long> ids = new LinkedHashSet<>();
        for (String part : value.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignore) {
            }
        }
        return ids;
    }

    static String formatExcluded(Set<Long> ids) {
        final StringBuilder value = new StringBuilder();
        for (long id : ids) {
            if (value.length() > 0) {
                value.append(',');
            }
            value.append(id);
        }
        return value.toString();
    }

    static boolean canExclude(Collection<Long> visibleIds, Set<Long> excluded, long id) {
        int left = 0;
        for (long visible : visibleIds) {
            if (visible != id && !excluded.contains(visible)) {
                left++;
            }
        }
        return left >= MIN_ACCOUNTS;
    }
}
