package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ColorPicker;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.aether.AetherAccounts;
import app.exteraless.aether.AetherChats;
import app.exteraless.aether.AetherFeed;
import app.exteraless.aether.AetherMark;
import app.exteraless.aether.AetherRemovedLoader;
import app.exteraless.aether.AetherState;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;
import tw.nekomimi.nekogram.config.ConfigItem;
import xyz.nextalone.nagram.NaConfig;

/**
 * How deleted messages look, and what of them is on this phone. Opens without a connection too: whoever has
 * disconnected still has them in the chats.
 */
public class AetherDeletedActivity extends ServiceListActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int ITEM_TRANSLUCENT = 1;
    private static final int ITEM_ICON = 2;
    private static final int ITEM_MARK = 3;
    private static final int ITEM_QUOTE = 4;
    private static final int ITEM_CLEAR = 5;
    private static final int ITEM_REMOVED = 6;

    private AetherDeletedPreview preview;
    private AetherSwatchesCell swatchesView;
    private TextView noteView;
    /** Null until it is known. */
    private Integer count;
    private AetherRemovedLoader removedLoader;

    @Override
    public boolean onFragmentCreate() {
        removedLoader = new AetherRemovedLoader(currentAccount, this::update);
        removedLoader.start(getNotificationCenter());
        getNotificationCenter().addObserver(this, NotificationCenter.aetherSyncDidChange);
        loadCount();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        removedLoader.stop(getNotificationCenter());
        getNotificationCenter().removeObserver(this, NotificationCenter.aetherSyncDidChange);
        super.onFragmentDestroy();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The person may be back from restoring some
        removedLoader.load();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        loadCount();
    }

    private void loadCount() {
        AetherFeed.loadCount(currentAccount, loaded -> {
            count = loaded;
            update();
        });
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEAetherDeletedMessages);
    }

    @Override
    protected void createViews(Context context) {
        preview = new AetherDeletedPreview(context, getResourceProvider(), currentAccount);
        swatchesView = new AetherSwatchesCell(context, getResourceProvider(), this::chooseColor);
        swatchesView.bind(true);
        noteView = AetherNote.create(context, getResourceProvider());
        noteView.setPadding(dp(24), dp(10), dp(24), dp(12));
        noteView.setText(getString(R.string.OEAetherFilesNote));
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        // As on the Aether page: the Segments divider style needs it
        listView.setLegacySections(true);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustom(preview, LayoutHelper.WRAP_CONTENT));
        items.add(toggle(ITEM_TRANSLUCENT, R.string.OEAetherTranslucent, null, NaConfig.INSTANCE.getTranslucentDeletedMessages()));
        items.add(toggle(ITEM_ICON, R.string.OEAetherMarkIcon, null, NaConfig.INSTANCE.getUseDeletedIcon()));
        items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_MARK, 0, getString(R.string.OEAetherMark), null, mark())));
        items.add(UItem.asCustom(swatchesView, LayoutHelper.WRAP_CONTENT));
        items.add(toggle(ITEM_QUOTE, R.string.OEAetherQuote, getString(R.string.OEAetherQuoteInfo), NaConfig.INSTANCE.getReplyToDeletedAsQuote()));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEAetherOnThisPhone)));
        int removed = removedLoader.list() != null ? removedLoader.list().total : 0;
        items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(ITEM_REMOVED, R.drawable.aether_removed_24,
                getString(R.string.OEAetherRemoved), getString(R.string.OEAetherRemovedInfo), removed > 0 ? AetherText.number(removed) : null)));
        CharSequence info = count != null ? formatPluralString("OEAetherClearInfo", count, AetherText.number(count)) : null;
        UItem clear;
        if (count != null && count > 0) {
            clear = ServiceRowCell.Factory.asDanger(ITEM_CLEAR, R.drawable.aether_clear_24, getString(R.string.OEAetherClear), info);
        } else {
            clear = ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asOff(ITEM_CLEAR, R.drawable.aether_clear_24, getString(R.string.OEAetherClear)));
            clear.subtext = info;
        }
        items.add(clear);
        items.add(UItem.asCustomShadow(noteView, LayoutHelper.WRAP_CONTENT));
    }

    private static UItem toggle(int id, int title, CharSequence info, ConfigItem config) {
        return ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asSwitch(id, 0, getString(title), info, config.Bool()));
    }

    /** The word on a deleted message. */
    private static String mark() {
        String custom = NaConfig.INSTANCE.getCustomDeletedMark().String();
        return custom.isEmpty() ? getString(R.string.DeletedMessage) : custom;
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ITEM_TRANSLUCENT:
                NaConfig.INSTANCE.getTranslucentDeletedMessages().toggleConfigBool();
                onLookChanged();
                break;
            case ITEM_ICON:
                NaConfig.INSTANCE.getUseDeletedIcon().toggleConfigBool();
                onLookChanged();
                break;
            case ITEM_MARK:
                askForMark();
                break;
            case ITEM_QUOTE:
                NaConfig.INSTANCE.getReplyToDeletedAsQuote().toggleConfigBool();
                update();
                break;
            case ITEM_REMOVED:
                presentFragment(new AetherRemovedActivity());
                break;
            case ITEM_CLEAR:
                askAndClear();
                break;
        }
    }

    private void onLookChanged() {
        preview.update();
        swatchesView.bind(true);
        update();
        AetherChats.redrawOpen();
    }

    private void askForMark() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        ConfigItem config = NaConfig.INSTANCE.getCustomDeletedMark();
        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        editText.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        editText.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        editText.setHandlesColor(getThemedColor(Theme.key_chat_TextSelectionCursor));
        editText.setBackground(null);
        editText.setSingleLine(true);
        editText.setLineColors(getThemedColor(Theme.key_windowBackgroundWhiteInputField),
                getThemedColor(Theme.key_windowBackgroundWhiteInputFieldActivated), getThemedColor(Theme.key_text_RedRegular));
        editText.setPadding(0, 0, 0, dp(6));
        editText.setHint(getString(R.string.DeletedMessage));
        editText.setText(config.String());
        editText.setSelection(editText.length());
        FrameLayout layout = new FrameLayout(context);
        layout.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 24, 4, 24, 4));
        AlertDialog dialog = new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(getString(R.string.OEAetherMark))
                .setView(layout)
                .setPositiveButton(getString(R.string.OK), (d, which) -> {
                    config.setConfigString(editText.getText().toString().trim());
                    onLookChanged();
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        dialog.setOnShowListener(d -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        });
        showDialog(dialog);
    }

    private void chooseColor(int choice) {
        if (choice != AetherMark.OWN) {
            AetherMark.choose(choice, 0);
            onLookChanged();
            return;
        }
        int own = AetherMark.own();
        if (own != 0) {
            AetherMark.choose(AetherMark.OWN, own);
            onLookChanged();
        }
        showPalette(own);
    }

    private void showPalette(int own) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        // It also reports the color it is given in the beginning, which nobody has picked
        boolean[] ready = new boolean[1];
        ColorPicker picker = new ColorPicker(context, false, (color, num, applyNow) -> {
            if (ready[0]) {
                AetherMark.choose(AetherMark.OWN, color);
                onLookChanged();
            }
        }) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(300), MeasureSpec.EXACTLY));
            }
        };
        picker.setColor(own != 0 ? own : getThemedColor(Theme.key_featuredStickers_addButton), 0);
        picker.setType(-1, true, 1, 1, false, 0, false);
        BottomSheet sheet = new BottomSheet(context, false, getResourceProvider());
        // The preview has to be seen while the color changes
        sheet.setDimBehind(false);
        sheet.setCustomView(picker);
        showDialog(sheet);
        ready[0] = true;
    }

    private void askAndClear() {
        if (getParentActivity() == null || count == null) {
            return;
        }
        boolean connected = AetherAccounts.get().state(getUserConfig().getClientUserId()) == AetherState.CONNECTED;
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEAetherClear))
                .setMessage(formatPluralString(connected ? "OEAetherClearText" : "OEAetherClearTextDisconnected", count, AetherText.number(count)))
                .setPositiveButton(getString(R.string.OEAetherClearButton), (d, which) -> AetherFeed.clearCache(currentAccount, this::loadCount))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(dialog);
        // The buttons are there only now
        dialog.makeRed(AlertDialog.BUTTON_POSITIVE);
    }
}
