package app.exteraless.keyring.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.os.Bundle;

import org.telegram.messenger.R;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.services.ui.ServiceListActivity;

/** The Mauve Keyring page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class KeyringActivity extends ServiceListActivity {

    public KeyringActivity() {
        this(null);
    }

    public KeyringActivity(Bundle args) {
        super(args);
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEKeyring);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
    }
}
