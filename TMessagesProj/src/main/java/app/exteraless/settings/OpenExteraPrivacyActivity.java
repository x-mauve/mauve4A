package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;

import app.exteraless.OpenExteraConfig;
import app.exteraless.privacy.DeviceLock;
import app.exteraless.privatechats.SavedMessages;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/** Privacy settings of mauve, opened from Preferences. */
public class OpenExteraPrivacyActivity extends BaseNekoSettingsActivity {

    private int privateChatsRow;
    private int hideSavedMessagesRow;
    private int openSavedMessagesRow;
    private int savedMessagesInfoRow;
    private int protectRow;
    private int protectInfoRow;

    private Runnable pendingScroll;

    @Override
    protected void updateRows() {
        super.updateRows();

        privateChatsRow = addRow("privateChats");
        addRow();
        hideSavedMessagesRow = addRow("hideSavedMessages");
        openSavedMessagesRow = SavedMessages.isHidden() ? addRow() : -1;
        savedMessagesInfoRow = addRow();
        protectRow = addRow("protectPrivacy");
        protectInfoRow = addRow();
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        if (pendingScroll != null) {
            AndroidUtilities.runOnUIThread(pendingScroll);
            pendingScroll = null;
        }
        return true;
    }

    @Override
    public void scrollToRow(String key, Runnable unknown) {
        if (getParentLayout() == null) {
            // A link or the search opened the screen, and it still waits for the screen lock
            pendingScroll = () -> super.scrollToRow(key, unknown);
            return;
        }
        super.scrollToRow(key, unknown);
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEPrivacy);
    }

    @Override
    public int getSearchGuid() {
        return 30000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_secret;
    }

    @Override
    public String getSearchPrefix() {
        return "OEPrivacy";
    }

    @Override
    protected String getKey() {
        return "exteraless_privacy";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == privateChatsRow) {
            presentFragment(new OpenExteraPrivateChatsActivity());
        } else if (position == hideSavedMessagesRow) {
            toggleSavedMessages((TextCheckCell) view);
        } else if (position == openSavedMessagesRow) {
            SavedMessages.open(this);
        } else if (position == protectRow) {
            toggleProtection((TextCheckCell) view);
        }
    }

    private void toggleProtection(TextCheckCell cell) {
        if (OpenExteraConfig.protectPrivacy()) {
            OpenExteraConfig.protectPrivacy.setConfigBool(false);
            cell.setChecked(false);
            return;
        }
        if (!DeviceLock.isSet(getParentActivity())) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.OEProtectPrivacyNoLock)).show();
            return;
        }
        // Makes sure the check works on this device before it can keep the owner out
        DeviceLock.confirm(getParentActivity(), getString(R.string.OEProtectPrivacyPrompt), () -> {
            OpenExteraConfig.protectPrivacy.setConfigBool(true);
            listAdapter.notifyItemChanged(protectRow, PARTIAL);
        });
    }

    private void toggleSavedMessages(TextCheckCell cell) {
        final boolean hidden = !SavedMessages.isHidden();
        SavedMessages.setHidden(hidden);
        cell.setChecked(hidden);
        cell.setDivider(hidden);
        final int openRow = hideSavedMessagesRow + 1;
        updateRows();
        if (hidden) {
            listAdapter.notifyItemInserted(openRow);
        } else {
            listAdapter.notifyItemRemoved(openRow);
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_CHECK) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                if (position == protectRow) {
                    cell.setTextAndCheck(getString(R.string.OEProtectPrivacy), OpenExteraConfig.protectPrivacy(), false);
                } else {
                    cell.setTextAndCheck(getString(R.string.OEHideSavedMessages),
                            SavedMessages.isHidden(), SavedMessages.isHidden());
                }
            } else if (holder.getItemViewType() == TYPE_SETTINGS) {
                ((TextSettingsCell) holder.itemView).setText(getString(position == privateChatsRow
                        ? R.string.OEPrivateChats : R.string.OEOpenSavedMessages), false);
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                if (position == savedMessagesInfoRow) {
                    cell.setText(getString(R.string.OEHideSavedMessagesInfo));
                } else {
                    cell.setText(position == protectInfoRow ? getString(R.string.OEProtectPrivacyInfo) : null);
                }
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == hideSavedMessagesRow || position == protectRow) {
                return TYPE_CHECK;
            }
            return position == privateChatsRow || position == openSavedMessagesRow ? TYPE_SETTINGS : TYPE_INFO_PRIVACY;
        }
    }
}
