package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.api.dto.BadgeDTO;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.badges.ExtraBadgesController;

/** The own account as other people with mauve see it: its profile and its row in the chat list. */
public final class OrbitMarkPreview extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final BackupImageView profileAvatar;
    private final SimpleTextView profileName;
    private final TextView profileMark;
    private final LinearLayout chatRow;
    private final GradientDrawable chatBackground = new GradientDrawable();
    private final BackupImageView chatAvatar;
    private final SimpleTextView chatName;
    private final TextView chatText;
    private final TextView chatTime;
    private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable profileBadge;
    private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable chatIcon;
    private final Drawable chatMark = ExtraBadgesController.getClientMarkDrawable(dp(18));

    private BadgeDTO badge;
    private boolean mark;
    private boolean bound;

    public OrbitMarkPreview(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(24), dp(18), dp(18));
        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        profileAvatar = new BackupImageView(context);
        profileAvatar.setRoundRadius(dp(40));
        addView(profileAvatar, LayoutHelper.createLinear(80, 80, Gravity.CENTER_HORIZONTAL));

        profileName = createName(context, 20);
        profileName.setWidthWrapContent(true);
        profileBadge = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(profileName, dp(24), AnimatedEmojiDrawable.CACHE_TYPE_KEYBOARD);
        addView(profileName, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 26, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));

        profileMark = createText(context, 14);
        profileMark.setGravity(Gravity.CENTER);
        SpannableStringBuilder text = new SpannableStringBuilder("x ").append(getString(R.string.OEProfileClientMark));
        text.setSpan(new ColoredImageSpan(R.drawable.msg_exteraless_seal), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        profileMark.setText(text);
        addView(profileMark, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        chatRow = new LinearLayout(context);
        chatRow.setGravity(Gravity.TOP);
        chatRow.setPadding(dp(12), dp(12), dp(12), dp(12));
        chatBackground.setCornerRadius(dp(16));
        chatRow.setBackground(chatBackground);
        chatAvatar = new BackupImageView(context);
        chatAvatar.setRoundRadius(dp(24));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        chatName = createName(context, 16);
        chatName.setGravity(side | Gravity.CENTER_VERTICAL);
        chatIcon = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(chatName, dp(20), AnimatedEmojiDrawable.CACHE_TYPE_KEYBOARD);
        chatIcon.center = rtl;
        chatName.setRightDrawable(chatIcon);
        texts.addView(chatName, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 22));
        chatText = createText(context, 14);
        chatText.setGravity(side);
        chatText.setText(getString(R.string.OEOrbitPreviewChat));
        texts.addView(chatText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        chatTime = createText(context, 13);
        chatTime.setText(LocaleController.getInstance().getFormatterDay().format(System.currentTimeMillis()));

        LayoutParams avatarParams = LayoutHelper.createLinear(48, 48);
        LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 12, 0, 12, 0);
        LayoutParams timeParams = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        chatRow.addView(rtl ? chatTime : chatAvatar, rtl ? timeParams : avatarParams);
        chatRow.addView(texts, textsParams);
        chatRow.addView(rtl ? chatAvatar : chatTime, rtl ? avatarParams : timeParams);
        addView(chatRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));
        updateColors();
    }

    private static SimpleTextView createName(Context context, int size) {
        SimpleTextView view = new SimpleTextView(context);
        view.setTextSize(size);
        view.setTypeface(AndroidUtilities.bold());
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setDrawablePadding(dp(4));
        return view;
    }

    private static TextView createText(Context context, int size) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        return view;
    }

    /**
     * @param badge null for none
     * @param mark  whether the mark is shown to other people
     */
    public void setState(TLRPC.User user, BadgeDTO badge, boolean mark) {
        boolean animated = bound && isAttachedToWindow();
        avatarDrawable.setInfo(user);
        profileAvatar.setForUserOrChat(user, avatarDrawable);
        chatAvatar.setForUserOrChat(user, avatarDrawable);
        String name = UserObject.getUserName(user);
        profileName.setText(name);
        chatName.setText(name);

        if (!bound || this.mark != mark) {
            // Keeps its place, so the card doesn't jump under the switch
            AndroidUtilities.updateViewVisibilityAnimated(profileMark, mark, 1f, false, animated);
        }
        if (badge != null) {
            profileBadge.set(badge.getDocumentId(), animated);
            chatIcon.set(badge.getDocumentId(), animated);
        } else {
            profileBadge.set((Drawable) null, false);
            // Real chats have room for one icon, and the badge comes first
            chatIcon.set(mark ? chatMark : null, animated);
        }
        // A new icon forgets the color
        updateIconColors();
        profileName.setRightDrawable(badge != null ? profileBadge : null);
        this.badge = badge;
        this.mark = mark;
        bound = true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        profileBadge.attach();
        chatIcon.attach();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        profileBadge.detach();
        chatIcon.detach();
    }

    @Override
    public void updateColors() {
        int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        int muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        profileName.setTextColor(text);
        chatName.setTextColor(text);
        profileMark.setTextColor(muted);
        chatText.setTextColor(muted);
        chatTime.setTextColor(muted);
        chatBackground.setColor(Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider));
        updateIconColors();
    }

    private void updateIconColors() {
        int color = Theme.getColor(Theme.key_chats_verifiedBackground, resourcesProvider);
        profileBadge.setColor(color);
        chatIcon.setColor(color);
        profileName.invalidate();
        chatName.invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
        colors.add(Theme.key_chats_verifiedBackground);
        colors.add(Theme.key_windowBackgroundGray);
    }

    /** One picture for a screen reader: the views inside repeat the name and say nothing about the icons. */
    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        StringBuilder text = new StringBuilder(profileName.getText());
        if (badge != null && !TextUtils.isEmpty(badge.getText())) {
            text.append('\n').append(badge.getText());
        }
        if (mark) {
            text.append('\n').append(getString(R.string.OEProfileClientMark));
        }
        info.setContentDescription(text);
    }
}
