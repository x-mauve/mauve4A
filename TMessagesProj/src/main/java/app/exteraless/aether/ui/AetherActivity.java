package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.services.ui.ServiceListActivity;

/** The Aether page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class AetherActivity extends ServiceListActivity {

    private LinearLayout headerView;

    public AetherActivity() {
        this(null);
    }

    public AetherActivity(Bundle args) {
        super(args);
    }

    // The name stands under the logo
    @Override
    protected CharSequence title() {
        return null;
    }

    @Override
    protected boolean hasHeader() {
        return false;
    }

    @Override
    protected void createViews(Context context) {
        headerView = new LinearLayout(context);
        headerView.setOrientation(LinearLayout.VERTICAL);
        headerView.setGravity(Gravity.CENTER_HORIZONTAL);
        headerView.setPadding(0, dp(40 - AetherLogoView.MARGIN), 0, 0);
        headerView.addView(new AetherLogoView(context, getResourceProvider()));
        TextView titleView = new TextView(context);
        titleView.setText(getString(R.string.OEAether));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        titleView.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        headerView.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 18 - AetherLogoView.MARGIN, 0, 0));
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustomShadow(headerView, LayoutHelper.WRAP_CONTENT));
    }
}
