package app.exteraless.orbit.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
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
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.util.ArrayList;

import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.OrbitConnections;

/** A screen of Orbit: a list of rounded sections that follows the state of Orbit. */
abstract class OrbitListActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    protected UniversalRecyclerView listView;

    protected OrbitListActivity() {
        this(null);
    }

    protected OrbitListActivity(Bundle args) {
        super(args);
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

    protected boolean hasBackButton() {
        return true;
    }

    /** What covers the end of the list besides the system bars. */
    protected int bottomOverlay() {
        return 0;
    }

    protected final boolean isConnected() {
        return OrbitConnections.get().isConnected(getUserConfig().getClientUserId());
    }

    /** User id of the account that holds the backup, 0 for none. */
    static long backupUserId() {
        int account = CloudBackup.account();
        return account >= 0 ? UserConfig.getInstance(account).getClientUserId() : 0;
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitConfigDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.mainUserInfoChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitConfigDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.mainUserInfoChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        update();
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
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
        listView.setPadding(listView.getPaddingLeft(), listView.getPaddingTop(), listView.getPaddingRight(),
                bottom + BaseFragmentSimpleGlass.getOverscan(bottom) + bottomOverlay());
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }
}
