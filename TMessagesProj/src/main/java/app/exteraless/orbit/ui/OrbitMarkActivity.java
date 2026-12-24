package app.exteraless.orbit.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import com.exteragram.messenger.api.dto.BadgeDTO;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.OpenExteraConfig;
import app.exteraless.backup.CloudBackup;
import app.exteraless.badges.ClientMarkSync;
import app.exteraless.badges.ExtraBadgesController;
import app.exteraless.badges.OwnBadge;
import app.exteraless.orbit.Orbit;
import app.exteraless.services.ui.ServiceRowCell;

/** How others see this account, and whose marks and badges are shown here. The latter works without connecting. */
public class OrbitMarkActivity extends OrbitListActivity {

    private static final int ITEM_OWN_MARK = 1;
    private static final int ITEM_BADGE = 2;
    private static final int ITEM_MARKS = 3;
    private static final int ITEM_BADGES = 4;

    private OrbitMarkPreview preview;

    @Override
    protected CharSequence title() {
        return getString(R.string.OEOrbitMarkTitle);
    }

    @Override
    protected void createViews(Context context) {
        preview = new OrbitMarkPreview(context, getResourceProvider());
        updatePreview();
    }

    @Override
    protected void update() {
        if (preview != null) {
            updatePreview();
        }
        super.update();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.orbitConfigDidLoad) {
            // Badges may have just been switched on
            OwnBadge.refresh(getUserConfig().getClientUserId());
        }
        super.didReceivedNotification(id, account, args);
    }

    @Override
    public void onResume() {
        super.onResume();
        OwnBadge.refresh(getUserConfig().getClientUserId());
    }

    private BadgeDTO ownBadge() {
        return OwnBadge.isAvailable() ? OwnBadge.lastKnown(getUserConfig().getClientUserId()) : null;
    }

    private void updatePreview() {
        TLRPC.User user = getUserConfig().getCurrentUser();
        if (user != null) {
            preview.setState(user, ownBadge(), ClientMarkSync.isAvailable() && OpenExteraConfig.showClientMark.Bool());
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        boolean marks = ClientMarkSync.isAvailable();
        boolean badges = OwnBadge.isAvailable();
        if (!marks && !badges) {
            items.add(UItem.asShadow(whyNothing()));
            return;
        }
        if (isConnected()) {
            fillYou(items, marks);
        }
        items.add(UItem.asHeader(getString(R.string.OEOrbitOthers)));
        if (marks) {
            items.add(ServiceRowCell.Factory.asSwitch(ITEM_MARKS, 0, getString(R.string.OEOrbitShowMarks),
                    getString(R.string.OEOrbitShowMarksInfo), OpenExteraConfig.showOthersMarks.Bool()));
        }
        if (badges) {
            items.add(ServiceRowCell.Factory.asSwitch(ITEM_BADGES, 0, getString(R.string.OEOrbitShowBadges),
                    getString(R.string.OEOrbitShowBadgesInfo), OpenExteraConfig.showExtraBadges.Bool()));
        }
        items.add(UItem.asShadow(getString(R.string.OEGeneralShowExtraBadgesInfo)));
    }

    private void fillYou(ArrayList<UItem> items, boolean marks) {
        items.add(UItem.asCustom(preview, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(getString(R.string.OEOrbitPreviewNote)));
        BadgeDTO badge = ownBadge();
        if (!marks && badge == null) {
            return;
        }
        items.add(UItem.asHeader(getString(R.string.OEOrbitYou)));
        if (marks) {
            boolean several = CloudBackup.accounts().size() > 1;
            items.add(ServiceRowCell.Factory.asSwitch(ITEM_OWN_MARK, R.drawable.msg_exteraless_seal, getString(R.string.OEOrbitShowOwnMark),
                    getString(several ? R.string.OEOrbitMarkInfoAll : R.string.OEOrbitShowOwnMarkInfo), OpenExteraConfig.showClientMark.Bool()));
        }
        if (badge != null) {
            items.add(ServiceRowCell.Factory.asValue(ITEM_BADGE, R.drawable.msg_fave, getString(R.string.OEOrbitBadge),
                    getString(R.string.OEOrbitBadgeGiven), badge.getText()));
        }
        items.add(UItem.asShadow(null));
    }

    /** Links open this screen even when Orbit has nothing for it. */
    private static CharSequence whyNothing() {
        return Orbit.isBelowMinimumVersion() ? OrbitActivity.outdatedText()
                : getString(Orbit.config() == null ? R.string.OEOrbitUnreachable : R.string.OEOrbitMarksOff);
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ITEM_OWN_MARK) {
            OpenExteraConfig.showClientMark.toggleConfigBool();
            ClientMarkSync.onSwitchChanged();
        } else if (item.id == ITEM_MARKS) {
            OpenExteraConfig.showOthersMarks.toggleConfigBool();
            onOthersChanged();
        } else if (item.id == ITEM_BADGES) {
            OpenExteraConfig.showExtraBadges.toggleConfigBool();
            onOthersChanged();
        } else {
            return;
        }
        update();
    }

    private void onOthersChanged() {
        ExtraBadgesController.onSettingsChanged();
        // The screens below ask for marks and badges only while they bind their names
        if (getParentLayout() != null) {
            getParentLayout().rebuildAllFragmentViews(false, false);
        }
    }
}
