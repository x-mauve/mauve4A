package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

/**
 * A sheet of Keyring: a handle, a content that scrolls and buttons that stay in sight. It closes when the app goes
 * away or the phone is turned.
 */
abstract class KeyringSheet extends BottomSheet {

    /** The sides of the content. */
    static final int SIDE = 24;

    protected final BaseFragment from;
    protected final LinearLayout body;
    protected final LinearLayout footer;
    private final ScrollView scrollView;
    private KeyringAway away;
    private boolean closed;

    /** @param secret the sheet shows or takes a secret, so no picture of it may be taken */
    KeyringSheet(BaseFragment from, boolean secret) {
        super(from.getParentActivity(), true, from.getResourceProvider());
        this.from = from;
        if (secret) {
            KeyringWindows.secure(getWindow());
        }
        fixNavigationBar();
        setApplyTopPadding(false);
        setApplyBottomPadding(false);

        Context context = getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(10), 0, dp(16));

        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(dp(2), color(Theme.key_sheet_scrollUp)));
        content.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));

        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(SIDE), 0, dp(SIDE), 0);
        body.setClipToPadding(false);
        scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(body, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        content.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 1f));

        footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.VERTICAL);
        content.addView(footer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        setCustomView(content);
    }

    /** Not through the fragment: it would close the sheet whenever the app pauses. */
    void open() {
        away = new KeyringAway(from.getParentActivity(), false, this::close);
        show();
    }

    /** Closes without a question. */
    void close() {
        if (!closed) {
            leave();
        }
        super.dismiss();
    }

    boolean isClosed() {
        return closed;
    }

    /** Every way the person closes the sheet comes here: a swipe, back, a tap outside, Cancel. */
    @Override
    public void dismiss() {
        if (!closed) {
            if (isBusy() || !mayClose()) {
                // A swipe has already moved the sheet away
                containerView.animate().translationY(0).setDuration(200).start();
                return;
            }
            leave();
        }
        super.dismiss();
    }

    @Override
    public void onBackPressed() {
        dismiss();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return !isBusy() && !scrollView.canScrollVertically(-1);
    }

    private void leave() {
        closed = true;
        if (away != null) {
            away.stop();
        }
        onClose();
    }

    /** An answer is on the way, and the sheet stays until it comes. */
    boolean isBusy() {
        return false;
    }

    /** False to stay, for example to ask first. */
    boolean mayClose() {
        return true;
    }

    /** Wipe what was typed. Once. */
    void onClose() {
    }

    void addTitle(CharSequence text) {
        TextView title = text(24, Theme.key_dialogTextBlack);
        title.setTypeface(AndroidUtilities.bold());
        title.setText(text);
        body.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));
    }

    /** The account the sheet is about: its avatar, its name and a line under it. */
    void addAccount(int account, CharSequence info) {
        Context context = getContext();
        TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        boolean rtl = LocaleController.isRTL;

        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(20));
        if (user != null) {
            AvatarDrawable placeholder = new AvatarDrawable();
            placeholder.setInfo(user);
            avatar.setForUserOrChat(user, placeholder);
        }

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(16, Theme.key_dialogTextBlack);
        name.setTypeface(AndroidUtilities.bold());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setText(UserObject.getUserName(user));
        texts.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        TextView line = text(13, Theme.key_dialogTextGray3);
        line.setText(info);
        texts.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 14, 0, rtl ? 14 : 0, 0);
        if (rtl) {
            row.addView(texts, textsParams);
            row.addView(avatar, LayoutHelper.createLinear(40, 40));
        } else {
            row.addView(avatar, LayoutHelper.createLinear(40, 40));
            row.addView(texts, textsParams);
        }
        body.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    TextView text(int size, int colorKey) {
        TextView view = new TextView(getContext());
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTextColor(color(colorKey));
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        return view;
    }

    int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
