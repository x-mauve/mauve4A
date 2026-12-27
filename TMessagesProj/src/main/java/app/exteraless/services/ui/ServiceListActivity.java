package app.exteraless.services.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.Bulletin;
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

/**
 * A screen of a mauve service: a list of rounded sections. It can be a bottom tab, with {@code hasMainTabs}
 * in the arguments, or a pushed screen without it.
 */
public abstract class ServiceListActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate {

    protected UniversalRecyclerView listView;
    protected boolean hasMainTabs;
    private int tabsHeight;
    private int miniPlayerPadding;

    protected ServiceListActivity() {
        this(null);
    }

    protected ServiceListActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
        return super.onFragmentCreate();
    }

    protected abstract CharSequence title();

    protected abstract void fillItems(ArrayList<UItem> items, UniversalAdapter adapter);

    protected void onItemClick(UItem item, View view, int position, float x, float y) {
    }

    /** Creates the views that go into the list, which asks for its items right after. */
    protected void createViews(Context context) {
    }

    /** Shows the current state. Does nothing until the view is there. */
    protected void update() {
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    /** False when the list starts right under the status bar, and the header only holds the back button above it. */
    protected boolean hasHeader() {
        return true;
    }

    protected boolean hasBackButton() {
        return !hasMainTabs;
    }

    /** What covers the end of the list besides the system bars. */
    protected int bottomOverlay() {
        return tabsHeight + miniPlayerPadding;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        // The bar style may change while the page is alive, and the view is rebuilt then
        tabsHeight = hasMainTabs ? dp(MainTabsUiHelper.getTabsViewHeightDp()) : 0;
        setHasOwnBackground(true);
        if (hasBackButton()) {
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        }
        simpleActionBar.setTitle(title());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        createViews(context);

        FrameLayout contentView = new FrameLayout(context);
        ThemeBind.backgroundColor(contentView, Theme.key_windowBackgroundGray, getResourceProvider());
        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, null);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);
        contentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        if (hasMainTabs) {
            // Inside the tabs nobody but the page itself listens to the insets
            ViewCompat.setOnApplyWindowInsetsListener(contentView, this::onInsetsInternal);
        }
        return fragmentView = contentView;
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
                return mSystemInsets.bottom + bottomOverlay();
            }
        });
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
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        updateListPadding();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        updateListPadding();
    }

    /** The base class pads the list for the header and the system bars; the overlay comes on top of that. */
    protected final void updateListPadding() {
        if (listView == null) {
            return;
        }
        int bottom = mSystemInsets.bottom;
        int top = listView.getPaddingTop();
        if (!hasHeader()) {
            int inset = Math.max(mSystemInsets.top, AndroidUtilities.statusBarHeight);
            top = inset + BaseFragmentSimpleGlass.getOverscan(inset);
        }
        listView.setPadding(listView.getPaddingLeft(), top, listView.getPaddingRight(),
                bottom + BaseFragmentSimpleGlass.getOverscan(bottom) + bottomOverlay());
    }

    @Override
    protected boolean useFadeDrawableForActionBar() {
        return hasHeader();
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return !hasMainTabs;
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

    @Override
    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    @Override
    public GlassSourceRenderNode getEdgeBlurSource() {
        return getBaseSimpleGlass().getEdgeBlurSource();
    }
}
