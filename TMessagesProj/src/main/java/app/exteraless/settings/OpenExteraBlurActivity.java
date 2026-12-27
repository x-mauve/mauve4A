package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LiteModeSettingsActivity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.MainTabsUiHelper;
import tw.nekomimi.nekogram.config.ConfigItem;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;
import xyz.nextalone.nagram.NaConfig;

/** Where blur is used. The first switch turns off everything that needs it. */
public class OpenExteraBlurActivity extends BaseNekoSettingsActivity {

    /** Links to these rows lead to Appearance, where the first of them used to be. */
    private static final Set<String> LINKED_ROWS = new HashSet<>(Arrays.asList(
            "forceBlur", "chatTopBlur", "chatBottomBlur", "navigationBlur", "glassOutline", "glassMessageMenu", "messageMenuBlur", "disableAvatarBlur"));

    private int forceBlurRow;
    private int blurDividerRow;

    private int chatsHeaderRow;
    private int chatTopBlurRow;
    private int chatBottomBlurRow;
    private int messageMenuBlurRow;
    private int glassMessageMenuRow;
    private int chatsDividerRow;

    private int interfaceHeaderRow;
    private int navigationBlurRow;
    private int glassOutlineRow;
    private int disableAvatarBlurRow;
    private int interfaceDividerRow;

    public static boolean hasRow(String key) {
        return LINKED_ROWS.contains(key);
    }

    @Override
    protected void updateRows() {
        super.updateRows();

        forceBlurRow = addRow("forceBlur");
        blurDividerRow = addRow();

        chatsHeaderRow = addRow("chatsHeader");
        chatTopBlurRow = addRow("chatTopBlur");
        chatBottomBlurRow = addRow("chatBottomBlur");
        messageMenuBlurRow = addRow("messageMenuBlur");
        glassMessageMenuRow = addRow("glassMessageMenu");
        chatsDividerRow = addRow();

        interfaceHeaderRow = addRow("interfaceHeader");
        navigationBlurRow = addRow("navigationBlur");
        glassOutlineRow = addRow("glassOutline");
        disableAvatarBlurRow = addRow("disableAvatarBlur");
        interfaceDividerRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEAppearanceBlur);
    }

    @Override
    public int getSearchGuid() {
        return 21500;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_blur_radial;
    }

    @Override
    public String getSearchPrefix() {
        return "OEAppearance";
    }

    @Override
    protected String getKey() {
        return "exteraless_appearance";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    private static boolean isBlurEnabled() {
        return LiteMode.isEnabledSetting(LiteMode.FLAG_CHAT_BLUR);
    }

    /** The option of a row that does nothing without blur, null for the other rows. */
    private ConfigItem getBlurOption(int position) {
        if (position == chatTopBlurRow) {
            return AppearanceConfig.chatTopBlur;
        } else if (position == chatBottomBlurRow) {
            return AppearanceConfig.chatBottomBlur;
        } else if (position == messageMenuBlurRow) {
            return AppearanceConfig.messageMenuBlur;
        } else if (position == glassMessageMenuRow) {
            return AppearanceConfig.glassMessageMenu;
        } else if (position == navigationBlurRow) {
            return AppearanceConfig.navigationBlur;
        }
        return null;
    }

    private boolean isRowEnabled(int position) {
        if (position == navigationBlurRow && MainTabsUiHelper.isMaterial3NavigationBar()) {
            return false;
        }
        return getBlurOption(position) == null || isBlurEnabled();
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (!isRowEnabled(position)) {
            return;
        }
        if (position == glassOutlineRow) {
            showGlassOutlineSelector();
            return;
        }
        final boolean enabled;
        if (position == forceBlurRow) {
            enabled = !isBlurEnabled();
            LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, enabled);
            listAdapter.notifyItemRangeChanged(blurDividerRow, rowCount - blurDividerRow);
        } else if (position == disableAvatarBlurRow) {
            enabled = NaConfig.INSTANCE.getDisableAvatarBlur().toggleConfigBool();
        } else {
            final ConfigItem option = getBlurOption(position);
            if (option == null) {
                return;
            }
            enabled = option.toggleConfigBool();
        }
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(enabled);
        }
        if (getParentLayout() != null) {
            getParentLayout().rebuildAllFragmentViews(false, false);
        }
        if (enabled && position != disableAvatarBlurRow) {
            showPowerSaverNotice();
        }
    }

    private void showPowerSaverNotice() {
        if (!LiteMode.isPowerSaverApplied() || getParentActivity() == null) {
            return;
        }
        BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info,
                        formatString(R.string.OEAppearancePowerSaverActive, LiteMode.getPowerSaverLevel()),
                        getString(R.string.OEAppearancePowerSaverSettings),
                        () -> presentFragment(new LiteModeSettingsActivity()))
                .show();
    }

    private static String[] getGlassOutlineOptions() {
        return new String[]{
                getString(R.string.OEAppearanceGlassOutlineGlare),
                getString(R.string.OEAppearanceGlassOutlineSolid),
                getString(R.string.OEAppearanceGlassOutlineHidden)
        };
    }

    private void showGlassOutlineSelector() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.OEAppearanceGlassOutline));
        builder.setItems(getGlassOutlineOptions(), (dialog, which) -> {
            AppearanceConfig.glassOutlineStyle.setConfigInt(which);
            listAdapter.notifyItemChanged(glassOutlineRow);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private class ListAdapter extends BaseListAdapter {

        ListAdapter(Context context) {
            super(context);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return super.isEnabled(holder) && isRowEnabled(holder.getAdapterPosition());
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    ((HeaderCell) holder.itemView).setText(getString(position == chatsHeaderRow
                            ? R.string.OEAppearanceBlurChats : R.string.OEAppearanceBlurInterface));
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == forceBlurRow) {
                        cell.setTextAndCheck(getString(R.string.OEAppearanceForceBlur), isBlurEnabled(), false);
                    } else if (position == chatTopBlurRow) {
                        cell.setTextAndCheck(getString(R.string.OEAppearanceChatTopBlur), AppearanceConfig.chatTopBlur.Bool(), true);
                    } else if (position == chatBottomBlurRow) {
                        cell.setTextAndCheck(getString(R.string.OEAppearanceChatBottomBlur), AppearanceConfig.chatBottomBlur.Bool(), true);
                    } else if (position == messageMenuBlurRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.OEAppearanceMessageMenuBlur), getString(R.string.OEAppearanceMessageMenuBlurInfo), AppearanceConfig.messageMenuBlur.Bool(), true, true);
                    } else if (position == glassMessageMenuRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.OEAppearanceGlassMessageMenu), getString(R.string.OEAppearanceGlassMessageMenuInfo), AppearanceConfig.glassMessageMenu.Bool(), true, false);
                    } else if (position == navigationBlurRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.OEAppearanceNavigationBlur), getString(R.string.OEAppearanceNavigationBlurInfo), AppearanceConfig.navigationBlur.Bool(), true, true);
                    } else if (position == disableAvatarBlurRow) {
                        cell.setTextAndCheck(getString(R.string.OEAppearanceDisableAvatarBlur), NaConfig.INSTANCE.getDisableAvatarBlur().Bool(), false);
                    }
                    cell.setEnabled(isRowEnabled(position), null);
                    break;
                }
                case TYPE_SETTINGS: {
                    final String[] options = getGlassOutlineOptions();
                    final int style = Math.max(0, Math.min(AppearanceConfig.glassOutlineStyle.Int(), options.length - 1));
                    ((TextSettingsCell) holder.itemView).setTextAndValue(getString(R.string.OEAppearanceGlassOutline), options[style], true);
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(position == blurDividerRow ? getString(R.string.OEAppearanceBlurInfo) : null);
                    cell.setBackground(Theme.getThemedDrawable(mContext,
                            position == interfaceDividerRow ? R.drawable.greydivider_bottom : R.drawable.greydivider,
                            Theme.key_windowBackgroundGrayShadow));
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == chatsHeaderRow || position == interfaceHeaderRow) {
                return TYPE_HEADER;
            } else if (position == blurDividerRow || position == chatsDividerRow || position == interfaceDividerRow) {
                return TYPE_INFO_PRIVACY;
            } else if (position == glassOutlineRow) {
                return TYPE_SETTINGS;
            }
            return TYPE_CHECK;
        }
    }
}
