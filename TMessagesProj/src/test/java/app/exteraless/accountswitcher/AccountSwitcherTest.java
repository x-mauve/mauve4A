package app.exteraless.accountswitcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class AccountSwitcherTest {

    private static Set<Long> set(Long... ids) {
        return new LinkedHashSet<>(Arrays.asList(ids));
    }

    @Test
    public void ignoresBrokenEntriesOfTheStoredList() {
        assertTrue(AccountSwitcher.parseExcluded("").isEmpty());
        assertTrue(AccountSwitcher.parseExcluded("x,,").isEmpty());
        final Set<Long> ids = set(5000000000L, 7L);
        assertEquals(ids, AccountSwitcher.parseExcluded(AccountSwitcher.formatExcluded(ids)));
    }

    @Test
    public void keepsAtLeastTwoAccounts() {
        assertFalse(AccountSwitcher.canExclude(Arrays.asList(1L, 2L), Collections.emptySet(), 1));
        assertTrue(AccountSwitcher.canExclude(Arrays.asList(1L, 2L, 3L), Collections.emptySet(), 1));
        // an account that is gone does not count
        assertTrue(AccountSwitcher.canExclude(Arrays.asList(1L, 2L, 3L), set(9L), 1));
    }

    @Test
    public void ordersByLoginTimeNotBySlot() {
        final long[] loginTime = {30, 10, 20};
        final List<Integer> accounts = new ArrayList<>(Arrays.asList(0, 1, 2));
        AccountSwitcher.sortByLoginTime(accounts, a -> loginTime[a]);
        assertEquals(Arrays.asList(1, 2, 0), accounts);
    }
}
