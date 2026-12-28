package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;

import app.exteraless.OpenExteraConfig;
import app.exteraless.privacy.DeviceLock;
import app.exteraless.privatechats.PrivateChats;
import app.exteraless.privatechats.SavedMessages;
import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.config.ConfigItem;
import tw.nekomimi.nekogram.filters.RegexFiltersSettingActivity;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.settings.GhostModeActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;
import xyz.nextalone.nagram.NaConfig;

/** Privacy settings of mauve, opened from Preferences. */
public class OpenExteraPrivacyActivity extends BaseNekoSettingsActivity {

    private int hiddenHeaderRow;
    private int privateChatsRow;
    private int hideSavedMessagesRow;
    private int openSavedMessagesRow;
    private int savedMessagesInfoRow;
    private int stealthHeaderRow;
    private int ghostRow;
    private int askStoryRow;
    private int datesHeaderRow;
    private int saveLastSeenRow;
    private int saveReadDateRow;
    private int messagesHeaderRow;
    private int regexRow;
    private int forwardProtectedRow;
    private int protectionHeaderRow;
    private int protectRow;
    private int protectInfoRow;

    private Runnable pendingScroll;

    @Override
    protected void updateRows() {
        super.updateRows();

        hiddenHeaderRow = addRow("hiddenChatsHeader");
        privateChatsRow = addRow("privateChats");
        hideSavedMessagesRow = addRow("hideSavedMessages");
        openSavedMessagesRow = SavedMessages.isHidden() ? addRow() : -1;
        savedMessagesInfoRow = addRow();
        stealthHeaderRow = addRow("stealthHeader");
        ghostRow = addRow("ayuGhost");
        askStoryRow = addRow(NaConfig.INSTANCE.getAskBeforeOpeningStory().getKey());
        addRow();
        datesHeaderRow = addRow("datesHeader");
        saveLastSeenRow = addRow(NaConfig.INSTANCE.getSaveLocalLastSeen().getKey());
        saveReadDateRow = addRow(NaConfig.INSTANCE.getSaveReadDate().getKey());
        addRow();
        messagesHeaderRow = addRow("messagesHeader");
        regexRow = addRow(NaConfig.INSTANCE.getRegexFiltersEnabled().getKey());
        forwardProtectedRow = addRow(NaConfig.INSTANCE.getForwardProtectedAsCopy().getKey());
        addRow();
        protectionHeaderRow = addRow("protectionHeader");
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
        } else if (position == ghostRow) {
            presentFragment(new GhostModeActivity());
        } else if (position == regexRow && !isOnSwitch(view, x)) {
            presentFragment(new RegexFiltersSettingActivity());
        } else if (configAt(position) != null) {
            ((TextCheckCell) view).setChecked(configAt(position).toggleConfigBool());
        } else if (position == protectRow) {
            toggleProtection((TextCheckCell) view);
        }
    }

    private ConfigItem configAt(int position) {
        if (position == askStoryRow) {
            return NaConfig.INSTANCE.getAskBeforeOpeningStory();
        } else if (position == saveLastSeenRow) {
            return NaConfig.INSTANCE.getSaveLocalLastSeen();
        } else if (position == saveReadDateRow) {
            return NaConfig.INSTANCE.getSaveReadDate();
        } else if (position == regexRow) {
            return NaConfig.INSTANCE.getRegexFiltersEnabled();
        } else if (position == forwardProtectedRow) {
            return NaConfig.INSTANCE.getForwardProtectedAsCopy();
        }
        return null;
    }

    private static boolean isOnSwitch(View view, float x) {
        return LocaleController.isRTL
                ? x <= AndroidUtilities.dp(76)
                : x >= view.getMeasuredWidth() - AndroidUtilities.dp(76);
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
                if (position == askStoryRow) {
                    cell.setTextAndValueAndCheck(getString(R.string.AskBeforeOpeningStory),
                            getString(R.string.AskBeforeOpeningStoryInfo), configAt(position).Bool(), true, false);
                } else if (position == saveLastSeenRow) {
                    cell.setTextAndValueAndCheck(getString(R.string.SaveLocalLastSeen),
                            getString(R.string.OESaveLastSeenInfo), configAt(position).Bool(), true, true);
                } else if (position == saveReadDateRow) {
                    cell.setTextAndValueAndCheck(getString(R.string.OEAyuSaveReadDate),
                            getString(R.string.OEAyuSaveReadDateInfo), configAt(position).Bool(), true, false);
                } else if (position == regexRow) {
                    cell.setTextAndValueAndCheck(getString(R.string.RegexFilters),
                            getString(R.string.RegexFiltersNotice), configAt(position).Bool(), true, true);
                } else if (position == forwardProtectedRow) {
                    cell.setTextAndValueAndCheck(getString(R.string.ForwardProtectedAsCopy),
                            getString(R.string.ForwardProtectedAsCopyInfo), configAt(position).Bool(), true, false);
                } else if (position == protectRow) {
                    cell.setTextAndCheck(getString(R.string.OEProtectPrivacy), OpenExteraConfig.protectPrivacy(), false);
                } else {
                    cell.setTextAndCheck(getString(R.string.OEHideSavedMessages),
                            SavedMessages.isHidden(), SavedMessages.isHidden());
                }
            } else if (holder.getItemViewType() == TYPE_SETTINGS) {
                bindSettings((TextSettingsCell) holder.itemView, position);
            } else if (holder.getItemViewType() == TYPE_HEADER) {
                ((HeaderCell) holder.itemView).setText(getString(position == hiddenHeaderRow
                        ? R.string.OEPrivacyHiddenHeader : position == stealthHeaderRow
                        ? R.string.OEPrivacyStealthHeader : position == datesHeaderRow
                        ? R.string.OEPrivacyDatesHeader : position == messagesHeaderRow
                        ? R.string.OEPrivacyMessagesHeader : R.string.OEPrivacyProtectionHeader));
            } else if (holder.getItemViewType() == TYPE_INFO_PRIVACY) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(getString(position == savedMessagesInfoRow
                        ? R.string.OEHideSavedMessagesInfo : R.string.OEProtectPrivacyInfo));
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        private void bindSettings(TextSettingsCell cell, int position) {
            if (position == privateChatsRow) {
                final int count = PrivateChats.getInstance(currentAccount).listedFolders().size();
                if (count == 0) {
                    cell.setText(getString(R.string.OEPrivateChats), true);
                } else {
                    cell.setTextAndValue(getString(R.string.OEPrivateChats), String.valueOf(count), true);
                }
            } else if (position == ghostRow) {
                cell.setTextAndValue(getString(R.string.GhostMode), getString(NekoConfig.isGhostModeActive()
                        ? R.string.PasswordOn : R.string.PasswordOff), true);
            } else {
                cell.setText(getString(R.string.OEOpenSavedMessages), false);
            }
        }

        private boolean isHeader(int position) {
            return position == hiddenHeaderRow || position == stealthHeaderRow || position == datesHeaderRow
                    || position == messagesHeaderRow || position == protectionHeaderRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (isHeader(position)) {
                return TYPE_HEADER;
            }
            if (position == hideSavedMessagesRow || position == protectRow || configAt(position) != null) {
                return TYPE_CHECK;
            }
            if (position == privateChatsRow || position == openSavedMessagesRow || position == ghostRow) {
                return TYPE_SETTINGS;
            }
            return position == savedMessagesInfoRow || position == protectInfoRow ? TYPE_INFO_PRIVACY : TYPE_SHADOW;
        }
    }
}
