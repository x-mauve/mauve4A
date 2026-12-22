package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import app.exteraless.backup.BackupActions;
import app.exteraless.backup.BackupActions.State;
import app.exteraless.backup.CloudBackup;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitBackup.Status;
import app.exteraless.privacy.BotAccountRouter;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

public class OpenExteraCloudActivity extends BaseNekoSettingsActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int TYPE_HERO = 100;

    private int heroRow;
    private int statusHeaderRow;
    private int accountRow;
    private int localDateRow;
    private int cloudDateRow;
    private int statusShadowRow;
    private int actionsHeaderRow;
    private int uploadRow;
    private int restoreRow;
    private int clearRow;
    private int actionsShadowRow;
    private int optionsHeaderRow;
    private int autoSyncRow;
    private int infoRow;

    private final BackupActions actions = new BackupActions(this, new BackupActions.Listener() {
        @Override
        public void onStateChanged(State newState) {
            state = newState;
            onBusyChanged();
        }

        @Override
        public void onResult(OrbitBackup.Result result) {
            setCloud(result);
        }
    });
    private State state = State.IDLE;
    /** Looking at the cloud before auto-sync goes on. */
    private boolean checking;
    /** The account the last look at the cloud was for. */
    private long checkedUserId;
    /** Answer to the last look at the cloud, null while it is on its way. */
    private OrbitBackup.Result cloud;
    private int checks;

    @Override
    public boolean onFragmentCreate() {
        checkCloud();
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitStateDidChange);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitStateDidChange);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.orbitStateDidChange) {
            notifyRows(accountRow, localDateRow, autoSyncRow);
            if (backupUserId() != checkedUserId) {
                checkCloud();
            }
        }
    }

    @Override
    protected void updateRows() {
        super.updateRows();
        heroRow = addRow();
        statusHeaderRow = addRow("cloudStatus");
        accountRow = CloudBackup.accounts().size() > 1 ? addRow("cloudAccount") : -1;
        localDateRow = addRow();
        cloudDateRow = addRow();
        statusShadowRow = addRow();
        actionsHeaderRow = addRow("cloudActions");
        uploadRow = addRow("cloudUpload");
        restoreRow = addRow("cloudRestore");
        clearRow = addRow("cloudClear");
        actionsShadowRow = addRow();
        optionsHeaderRow = addRow("cloudOptions");
        autoSyncRow = addRow("cloudAutoSync");
        infoRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OECloudTitle);
    }

    @Override
    public int getSearchGuid() {
        return 28000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.cloud_sync;
    }

    @Override
    public String getSearchPrefix() {
        return "OECloud";
    }

    @Override
    protected String getKey() {
        return "exteraless_cloud";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    private boolean hasCloudCopy() {
        return cloud != null && cloud.status == Status.OK;
    }

    private void checkCloud() {
        cloud = null;
        checkedUserId = backupUserId();
        int check = ++checks;
        notifyRows(cloudDateRow, restoreRow, clearRow);
        CloudBackup.check(result -> {
            if (check != checks) {
                // Another account was chosen meanwhile
                return;
            }
            setCloud(result);
        });
    }

    private void setCloud(OrbitBackup.Result result) {
        checks++;
        cloud = result != null ? result : OrbitBackup.Result.UNKNOWN;
        notifyRows(localDateRow, cloudDateRow, restoreRow, clearRow);
    }

    private void notifyRows(int... rows) {
        if (listAdapter == null) {
            return;
        }
        for (int row : rows) {
            if (row >= 0) {
                listAdapter.notifyItemChanged(row);
            }
        }
    }

    private void onBusyChanged() {
        notifyRows(uploadRow, restoreRow, clearRow, accountRow, localDateRow, cloudDateRow);
    }

    private boolean isIdle() {
        return state == State.IDLE && !checking;
    }

    private static long backupUserId() {
        int account = CloudBackup.account();
        return account >= 0 ? UserConfig.getInstance(account).getClientUserId() : 0;
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (!isIdle()) {
            return;
        }
        if (position == autoSyncRow) {
            if (CloudBackup.isAutoSync()) {
                CloudBackup.setAutoSync(false);
            } else {
                turnOnAutoSync();
            }
        } else if (position == accountRow) {
            actions.chooseAccount();
        } else if (position == uploadRow) {
            actions.save();
        } else if (position == restoreRow && hasCloudCopy()) {
            actions.askAndRestore();
        } else if (position == clearRow && hasCloudCopy()) {
            actions.askAndDelete();
        }
    }

    private void turnOnAutoSync() {
        checking = true;
        onBusyChanged();
        CloudBackup.check(result -> {
            checking = false;
            onBusyChanged();
            setCloud(result);
            if (result != null && result.status == Status.OK && !CloudBackup.isOwnCopy(result)) {
                actions.askWhatToKeep(result);
            } else if (result != null && (result.status == Status.OK || result.status == Status.EMPTY)) {
                CloudBackup.setAutoSync(true);
                actions.save();
            } else {
                actions.showError(R.string.CloudConfigSyncFailed, result);
            }
        });
    }

    private View createHero(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(32), dp(20), dp(32), dp(16));

        FrameLayout badge = new FrameLayout(context);
        badge.setBackground(Theme.createCircleDrawable(dp(84), getThemedColor(Theme.key_featuredStickers_addButton)));
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setImageResource(R.drawable.cloud_sync);
        icon.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_featuredStickers_buttonText), PorterDuff.Mode.SRC_IN));
        badge.addView(icon, LayoutHelper.createFrame(44, 44, Gravity.CENTER));
        layout.addView(badge, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL));

        TextView title = new TextView(context);
        title.setText(getString(R.string.OECloudHeroTitle));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 0));

        TextView subtitle = new TextView(context);
        subtitle.setText(getString(R.string.OECloudHeroText));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLineSpacing(dp(2), 1f);
        subtitle.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        layout.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));
        return layout;
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_HERO) {
                View view = createHero(mContext);
                view.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(view);
            }
            return super.onCreateViewHolder(parent, viewType);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            if (position == localDateRow || position == cloudDateRow) {
                return false;
            }
            return super.isEnabled(holder);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == statusHeaderRow) {
                        cell.setText(getString(R.string.OECloudStatus));
                    } else if (position == actionsHeaderRow) {
                        cell.setText(getString(R.string.OECloudActions));
                    } else if (position == optionsHeaderRow) {
                        cell.setText(getString(R.string.OECloudOptions));
                    }
                    break;
                }
                case TYPE_SETTINGS: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    cell.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                    if (position == accountRow) {
                        int account = CloudBackup.account();
                        cell.setTextAndValue(getString(R.string.OECloudAccount), account >= 0 ? BotAccountRouter.accountName(account) : "", true);
                    } else if (position == localDateRow) {
                        cell.setTextAndValue(getString(R.string.OECloudLocal), BackupActions.formatDate(CloudBackup.lastSynced()), true);
                    } else if (position == cloudDateRow) {
                        String value;
                        if (state == State.SAVING || state == State.DELETING || cloud == null) {
                            value = getString(R.string.OECloudChecking);
                        } else {
                            value = cloud.status == Status.OK || cloud.status == Status.EMPTY
                                    ? BackupActions.formatDate(cloud.updatedAt) : getString(R.string.OECloudUnknown);
                        }
                        cell.setTextAndValue(getString(R.string.OECloudRemote), value, false);
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    boolean hasCloud = hasCloudCopy();
                    if (position == uploadRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteBlueIcon, Theme.key_windowBackgroundWhiteBlueText4);
                        cell.setTextAndIcon(getString(state == State.SAVING ? R.string.OECloudUploading : R.string.OECloudUpload),
                                R.drawable.cloud_sync, true);
                        cell.setAlpha(isIdle() || state == State.SAVING ? 1f : 0.5f);
                    } else if (position == restoreRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(state == State.RESTORING ? R.string.OECloudRestoring : R.string.OECloudRestore),
                                R.drawable.msg_download, true);
                        cell.setAlpha(state == State.RESTORING || isIdle() && hasCloud ? 1f : 0.5f);
                    } else if (position == clearRow) {
                        cell.setColors(Theme.key_text_RedRegular, Theme.key_text_RedRegular);
                        cell.setTextAndIcon(getString(state == State.DELETING ? R.string.OECloudClearing : R.string.OECloudClear),
                                R.drawable.msg_delete, false);
                        cell.setAlpha(state == State.DELETING || isIdle() && hasCloud ? 1f : 0.5f);
                    }
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(getString(R.string.OECloudInfo));
                    cell.setBackground(Theme.getThemedDrawable(mContext, R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == autoSyncRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.OECloudAutoSync),
                                getString(R.string.OECloudAutoSyncInfo), CloudBackup.isAutoSync(), true, false);
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == heroRow) {
                return TYPE_HERO;
            } else if (position == statusHeaderRow || position == actionsHeaderRow || position == optionsHeaderRow) {
                return TYPE_HEADER;
            } else if (position == accountRow || position == localDateRow || position == cloudDateRow) {
                return TYPE_SETTINGS;
            } else if (position == statusShadowRow || position == actionsShadowRow) {
                return TYPE_SHADOW;
            } else if (position == infoRow) {
                return TYPE_INFO_PRIVACY;
            } else if (position == uploadRow || position == restoreRow || position == clearRow) {
                return TYPE_TEXT;
            }
            return TYPE_CHECK;
        }
    }
}
