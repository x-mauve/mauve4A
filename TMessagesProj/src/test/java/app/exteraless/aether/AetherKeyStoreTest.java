package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.After;
import org.junit.Test;

import java.util.Locale;

public class AetherKeyStoreTest {

    private final Locale before = Locale.getDefault();

    @After
    public void restoreLocale() {
        Locale.setDefault(before);
    }

    @Test
    public void makesKeysInEnglishAndRestoresTheLocale() throws Exception {
        Locale persian = new Locale("fa");
        Locale.setDefault(persian);
        assertEquals("en 5", AetherKeyStore.inEnglish(() -> Locale.getDefault().getLanguage() + String.format(" %d", 5)));
        assertEquals(persian, Locale.getDefault());
    }

    @Test
    public void restoresTheLocaleAfterAFailure() {
        Locale persian = new Locale("fa");
        Locale.setDefault(persian);
        assertThrows(IllegalStateException.class, () -> AetherKeyStore.inEnglish(() -> {
            throw new IllegalStateException();
        }));
        assertEquals(persian, Locale.getDefault());
    }
}
