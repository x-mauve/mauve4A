package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.MainTabsActivity;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.util.ArrayList;

import app.exteraless.appearance.MainTabsUiHelper;
import app.exteraless.appearance.SecondTab;
import app.exteraless.orbit.Orbit;
import app.exteraless.settings.OpenExteraSettingsActivity;

/** The Mauve Orbit page: a bottom tab with {@code hasMainTabs} in the arguments, a pushed screen without it. */
public class OrbitActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate {

    private static final int MENU_OTHER = 0;
    private static final int MENU_REFRESH = 1;
    private static final int MENU_SHOW_CONTACTS = 2;
    private static final int MENU_PREFERENCES = 3;

    private UniversalRecyclerView listView;
    private TextView placeholderView;

    private boolean hasMainTabs;
    private int tabsHeight;
    private int miniPlayerPadding;

    public OrbitActivity() {
        this(null);
    }

    public OrbitActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
        return super.onFragmentCreate();
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        // The bar style may change while the page is alive, and the view is rebuilt then
        tabsHeight = hasMainTabs ? dp(MainTabsUiHelper.getTabsViewHeightDp()) : 0;

        if (!hasMainTabs) {
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        }
        simpleActionBar.setTitle(getString(R.string.OEOrbit));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    refresh();
                } else if (id == MENU_SHOW_CONTACTS) {
                    // This page is destroyed by the change, so let the menu finish the click first
                    AndroidUtilities.runOnUIThread(() -> SecondTab.choose(SecondTab.CONTACTS));
                } else if (id == MENU_PREFERENCES) {
                    presentFragment(new OpenExteraSettingsActivity());
                }
            }
        });

        ActionBarMenuItem otherItem = simpleActionBar.createMenu().addItem(MENU_OTHER, R.drawable.ic_ab_other);
        otherItem.setContentDescription(getString(R.string.AccDescrMoreOptions));
        otherItem.addSubItem(MENU_REFRESH, R.drawable.msg_retry, getString(R.string.OEOrbitRefresh));
        if (hasMainTabs) {
            otherItem.addSubItem(MENU_SHOW_CONTACTS, R.drawable.msg_contacts, getString(R.string.OEOrbitShowContacts));
        }
        otherItem.addSubItem(MENU_PREFERENCES, R.drawable.msg_settings, getString(R.string.OEOrbitPreferences));

        placeholderView = new TextView(context);
        placeholderView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        placeholderView.setPadding(dp(21), dp(16), dp(21), dp(16));
        ThemeBind.textColor(placeholderView, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        placeholderView.setText(getString(R.string.OEOrbitPlaceholder));

        FrameLayout contentView = new FrameLayout(context);
        ThemeBind.backgroundColor(contentView, Theme.key_windowBackgroundGray, getResourceProvider());

        listView = new UniversalRecyclerView(this, this::fillItems, (item, view, position, x, y) -> {}, null);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);
        contentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        fragmentView = contentView;
        if (hasMainTabs) {
            // Inside the tabs nobody but the page itself listens to the insets
            ViewCompat.setOnApplyWindowInsetsListener(fragmentView, this::onInsetsInternal);
        }
        return fragmentView;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustom(placeholderView, LayoutHelper.WRAP_CONTENT));
    }

    private void refresh() {
        Orbit.refreshNow(success -> {
            if (fragmentView == null || isFinishing() || getParentActivity() == null) {
                return;
            }
            BulletinFactory.of(this).createSimpleBulletin(success ? R.raw.done : R.raw.error,
                    getString(success ? R.string.OEOrbitRefreshed : R.string.OEOrbitUnreachable)).show();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getTopOffset(int tag) {
                return AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight();
            }

            @Override
            public int getBottomOffset(int tag) {
                return mSystemInsets.bottom + tabsHeight + miniPlayerPadding;
            }
        });
        if (listView != null) {
            listView.adapter.update(false);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        Bulletin.removeDelegate(this);
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return !hasMainTabs;
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        updateListPadding();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        updateListPadding();
    }

    /** The base class pads the list for the header and the system bars; the tabs and the mini player come on top of that. */
    private void updateListPadding() {
        if (listView == null) {
            return;
        }
        int bottom = mSystemInsets.bottom;
        listView.setPadding(listView.getPaddingLeft(), listView.getPaddingTop(), listView.getPaddingRight(),
                bottom + BaseFragmentSimpleGlass.getOverscan(bottom) + tabsHeight + miniPlayerPadding);
    }

    @Override
    public void setMiniPlayerInset(float inset, int padding) {
        if (miniPlayerPadding != padding) {
            miniPlayerPadding = padding;
            updateListPadding();
        }
    }

    @Override
    public void onParentScrollToTop() {
        if (listView != null) {
            listView.smoothScrollToPosition(0);
        }
    }

    @Override
    public boolean canParentTabsSlide(MotionEvent ev, boolean forward) {
        return true;
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }
}
