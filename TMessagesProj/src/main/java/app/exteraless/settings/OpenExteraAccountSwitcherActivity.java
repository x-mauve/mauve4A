package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;

import app.exteraless.accountswitcher.AccountSwitcher;
import app.exteraless.appearance.AppearanceConfig;

/** Turns the account switcher on and picks the accounts it goes through. */
public class OpenExteraAccountSwitcherActivity extends BaseFragment {

    private static final int ID_ENABLED = 1;
    private static final int ID_BLUR = 2;
    // plus the position
    private static final int ID_CARD_BASE = 10;
    private static final int ID_ACCOUNT_BASE = 100;

    private UniversalRecyclerView listView;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.OEAccountSwitcher));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        final FrameLayout contentView = new FrameLayout(context);
        contentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, null);
        listView.setSections();
        listView.adapter.setApplyBackground(false);
        contentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        actionBar.setAdaptiveBackground(listView);

        fragmentView = contentView;
        return fragmentView;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final boolean enabled = AppearanceConfig.accountSwitcher();
        items.add(UItem.asCheck(ID_ENABLED, getString(R.string.OEAccountSwitcher)).setChecked(enabled));
        items.add(UItem.asShadow(getString(R.string.OEAccountSwitcherInfo)));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(UItem.asCheck(ID_BLUR, getString(R.string.OEAccountSwitcherBlur))
                    .setChecked(AppearanceConfig.accountSwitcherBlur())
                    .setEnabled(enabled));
            items.add(UItem.asShadow(getString(R.string.OEAccountSwitcherBlurInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.OEAccountSwitcherCard)));
        items.add(cardRow(AppearanceConfig.ACCOUNT_CARD_LEFT, R.string.OEAccountSwitcherCardLeft));
        items.add(cardRow(AppearanceConfig.ACCOUNT_CARD_CENTER, R.string.OEAccountSwitcherCardCenter));
        items.add(cardRow(AppearanceConfig.ACCOUNT_CARD_RIGHT, R.string.OEAccountSwitcherCardRight));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.OEAccountSwitcherAccounts)));
        for (int account : AccountSwitcher.visibleAccounts()) {
            items.add(AccountRow.of(ID_ACCOUNT_BASE + account, account)
                    .setChecked(AccountSwitcher.isIncluded(account))
                    .setEnabled(enabled));
        }
        items.add(UItem.asShadow(null));
    }

    private static UItem cardRow(int position, int title) {
        return UItem.asRadio(ID_CARD_BASE + position, getString(title))
                .setChecked(AppearanceConfig.accountSwitcherCard() == position)
                .setEnabled(AppearanceConfig.accountSwitcher());
    }

    private void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_ENABLED) {
            AppearanceConfig.accountSwitcher.setConfigBool(!AppearanceConfig.accountSwitcher());
        } else if (item.id == ID_BLUR) {
            // read on every swipe, there is nothing to rebuild
            AppearanceConfig.accountSwitcherBlur.setConfigBool(!AppearanceConfig.accountSwitcherBlur());
            listView.adapter.update(true);
            return;
        } else if (item.id >= ID_CARD_BASE && item.id < ID_ACCOUNT_BASE) {
            AppearanceConfig.accountSwitcherCard.setConfigInt(item.id - ID_CARD_BASE);
            listView.adapter.update(true);
            return;
        } else if (item.id >= ID_ACCOUNT_BASE) {
            final int account = item.id - ID_ACCOUNT_BASE;
            if (!AccountSwitcher.setIncluded(account, !AccountSwitcher.isIncluded(account))) {
                BulletinFactory.of(this)
                        .createErrorBulletin(getString(R.string.OEAccountSwitcherMinimum))
                        .show();
                return;
            }
        } else {
            return;
        }
        listView.adapter.update(true);
        if (getParentLayout() != null) {
            getParentLayout().rebuildFragments(0);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(false);
        }
    }

    /**
     * The row that leads here. It is grayed out without Compact Mode but stays clickable, to say why;
     * a disabled list item would swallow the tap.
     */
    public static final class EntryRow extends UItem.UItemFactory<EntryCell> {

        static {
            UItem.UItemFactory.setup(new EntryRow());
        }

        public static UItem of(int id, CharSequence title, CharSequence value, boolean grayed) {
            final UItem item = UItem.ofFactory(EntryRow.class);
            item.id = id;
            item.text = title;
            item.textValue = value;
            item.accent = grayed;
            return item;
        }

        @Override
        public EntryCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new EntryCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final EntryCell cell = (EntryCell) view;
            cell.grayed = item.accent;
            cell.setTextAndValue(item.text, item.textValue, divider);
            cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon,
                    item.accent ? Theme.key_windowBackgroundWhiteGrayText : Theme.key_windowBackgroundWhiteBlackText);
        }
    }

    private static final class EntryCell extends TextCell {

        private boolean grayed;

        EntryCell(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
        }

        // the cell repaints its value on every theme update, this is where it asks for the color
        @Override
        protected int processColor(int color) {
            return grayed ? Theme.getColor(Theme.key_windowBackgroundWhiteGrayText) : color;
        }
    }

    /** A checkbox with an account's avatar and name. The stock one loads avatars for the current account. */
    public static final class AccountRow extends UItem.UItemFactory<CheckBoxCell> {

        static {
            UItem.UItemFactory.setup(new AccountRow());
        }

        public static UItem of(int id, int account) {
            final UItem item = UItem.ofFactory(AccountRow.class);
            item.id = id;
            item.intValue = account;
            item.object = AccountSwitcher.user(account);
            return item;
        }

        @Override
        public CheckBoxCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            final CheckBoxCell cell = new CheckBoxCell(context, CheckBoxCell.TYPE_CHECK_BOX_USER, 21, true, resourcesProvider);
            cell.getCheckBoxRound().setColor(Theme.key_switch2TrackChecked, Theme.key_radioBackground, Theme.key_checkboxCheck);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final CheckBoxCell cell = (CheckBoxCell) view;
            final TLRPC.User user = (TLRPC.User) item.object;
            BackupImageView image = null;
            for (int i = 0; i < cell.getChildCount(); i++) {
                if (cell.getChildAt(i) instanceof BackupImageView) {
                    image = (BackupImageView) cell.getChildAt(i);
                    // before the first load, which setUserOrChat starts
                    image.getImageReceiver().setCurrentAccount(item.intValue);
                }
            }
            cell.setUserOrChat(user);
            if (image != null) {
                // the placeholder color depends on the account too
                final AvatarDrawable avatar = new AvatarDrawable();
                avatar.setInfo(item.intValue, user);
                image.setForUserOrChat(user, avatar);
            }
            cell.setChecked(item.checked, cell.itemId == item.id);
            cell.itemId = item.id;
            cell.setEnabled(item.enabled);
            cell.setNeedDivider(divider);
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.id == b.id && a.checked == b.checked && a.enabled == b.enabled && a.object == b.object;
        }
    }
}
