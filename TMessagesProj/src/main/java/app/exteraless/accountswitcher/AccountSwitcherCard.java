package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.LaunchActivity;

import java.util.List;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.MainTabsUiHelper;

/**
 * Shows which account a swipe leads to. It is a child of the activity's root rather than of the main screen,
 * which is rebuilt by the switch while the card is still on its way out.
 */
@SuppressLint("ViewConstructor")
public final class AccountSwitcherCard extends View {

    private static final int HEIGHT = 56;
    private static final int AVATAR = 40;
    private static final int TEXT_LEFT = 58;
    private static final int MAX_TEXT_WIDTH = 180;
    private static final int MARGIN = 8;
    private static final long FADE_IN_MS = 150;
    private static final long FADE_OUT_MS = 200;
    private static final long LINGER_MS = 600;
    private static final long SETTLE_MS = 150;

    private final ImageReceiver[] avatars;
    private final StaticLayout[] names;
    private final StaticLayout[] usernames;
    private final boolean[] unread;

    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint usernamePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int textWidth;
    private final int cardWidth;
    private float position;
    private ValueAnimator settling;

    private final Runnable hide = () -> animate().alpha(0).setDuration(FADE_OUT_MS)
            .withEndAction(() -> AndroidUtilities.removeFromParent(this)).start();

    private AccountSwitcherCard(Context context, List<Integer> accounts, int maxWidth) {
        super(context);
        namePaint.setTextSize(dp(15));
        namePaint.setTypeface(AndroidUtilities.bold());
        usernamePaint.setTextSize(dp(13));

        final int count = accounts.size();
        final String[] nameTexts = new String[count];
        final String[] usernameTexts = new String[count];
        avatars = new ImageReceiver[count];
        names = new StaticLayout[count];
        usernames = new StaticLayout[count];
        unread = new boolean[count];

        // one width for all accounts, so that the card holds still during the swipe
        float widest = 0;
        for (int i = 0; i < count; i++) {
            final int account = accounts.get(i);
            final TLRPC.User user = AccountSwitcher.user(account);
            nameTexts[i] = UserObject.getUserName(user);
            widest = Math.max(widest, namePaint.measureText(nameTexts[i]));
            final String username = UserObject.getPublicUsername(user);
            if (!TextUtils.isEmpty(username)) {
                usernameTexts[i] = "@" + username;
                widest = Math.max(widest, usernamePaint.measureText(usernameTexts[i]));
            }

            final AvatarDrawable drawable = new AvatarDrawable();
            drawable.setInfo(account, user);
            avatars[i] = new ImageReceiver(this);
            avatars[i].setCurrentAccount(account);
            avatars[i].setRoundRadius(dp(AVATAR / 2f));
            avatars[i].setForUserOrChat(user, drawable);
            unread[i] = MessagesStorage.getInstance(account).getMainUnreadCount() > 0;
        }
        // the avatar, the text, the divider and the dots
        final int fixed = dp(TEXT_LEFT + 12 + 1 + 10 + 4 + 14);
        textWidth = Math.max(dp(1), Math.min((int) Math.ceil(widest), Math.min(dp(MAX_TEXT_WIDTH), maxWidth - fixed)));
        cardWidth = fixed + textWidth;

        for (int i = 0; i < count; i++) {
            names[i] = line(nameTexts[i], namePaint);
            if (usernameTexts[i] != null) {
                usernames[i] = line(usernameTexts[i], usernamePaint);
            }
        }

        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            }
        });
        setElevation(dp(6));
    }

    private StaticLayout line(String text, TextPaint textPaint) {
        CharSequence line = Emoji.replaceEmoji(text, textPaint.getFontMetricsInt(), false);
        line = TextUtils.ellipsize(line, textPaint, textWidth, TextUtils.TruncateAt.END);
        return new StaticLayout(line, textPaint, textWidth, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
    }

    /** Fades a card in above the bar, at the place picked in the settings, replacing one that hasn't left yet. */
    static AccountSwitcherCard show(View tab, List<Integer> accounts, float position) {
        final LaunchActivity activity = LaunchActivity.instance;
        final View bar = (View) tab.getParent();
        if (activity == null || activity.frameLayout == null || bar == null) {
            return null;
        }
        final FrameLayout root = activity.frameLayout;
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            if (root.getChildAt(i) instanceof AccountSwitcherCard) {
                root.removeViewAt(i);
            }
        }

        final int[] rootLocation = new int[2];
        final int[] barLocation = new int[2];
        root.getLocationInWindow(rootLocation);
        bar.getLocationInWindow(barLocation);

        // the bar's wrapper is padded by the side system bars
        final View wrapper = (View) bar.getParent();
        final int minLeft = dp(MARGIN) + (wrapper != null ? wrapper.getPaddingLeft() : 0);
        final int maxRight = root.getWidth() - dp(MARGIN) - (wrapper != null ? wrapper.getPaddingRight() : 0);

        final AccountSwitcherCard card = new AccountSwitcherCard(tab.getContext(), accounts, maxRight - minLeft);
        card.position = position;
        final int free = Math.max(0, maxRight - minLeft - card.cardWidth);
        final int side = AppearanceConfig.accountSwitcherCard();
        final float left = minLeft + (side == AppearanceConfig.ACCOUNT_CARD_LEFT ? 0
                : side == AppearanceConfig.ACCOUNT_CARD_RIGHT ? free : free / 2f);
        final float barTop = barLocation[1] - rootLocation[1] + MainTabsUiHelper.getBackgroundInset();
        card.setTranslationX(left);
        card.setTranslationY(barTop - dp(MARGIN + HEIGHT));
        card.setAlpha(0);
        root.addView(card, new FrameLayout.LayoutParams(card.cardWidth, dp(HEIGHT), Gravity.TOP | Gravity.LEFT));
        card.animate().alpha(1).setDuration(FADE_IN_MS).start();
        return card;
    }

    void setPosition(float position) {
        this.position = position;
        invalidate();
    }

    /** Finishes the movement by itself: the tab that led it goes away with the old screen. */
    void settle(int target) {
        settling = ValueAnimator.ofFloat(position, target);
        settling.setDuration(SETTLE_MS);
        settling.setInterpolator(CubicBezierInterpolator.DEFAULT);
        settling.addUpdateListener(a -> setPosition((float) a.getAnimatedValue()));
        settling.start();
    }

    /** The finger is gone: stays a moment, then fades away. */
    void release() {
        removeCallbacks(hide);
        postDelayed(hide, LINGER_MS);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        for (ImageReceiver avatar : avatars) {
            avatar.onAttachedToWindow();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(hide);
        if (settling != null) {
            settling.cancel();
        }
        for (ImageReceiver avatar : avatars) {
            avatar.onDetachedFromWindow();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int count = avatars.length;
        final float within = Math.max(0, Math.min(count - 1, position));
        final int from = (int) within;
        final float fraction = within - from;
        final int background = Theme.getColor(Theme.key_windowBackgroundWhite);
        final float height = getHeight();

        paint.setColor(background);
        rect.set(0, 0, getWidth(), height);
        canvas.drawRoundRect(rect, height / 2f, height / 2f, paint);

        drawAvatar(canvas, from, 1f);
        if (fraction > 0) {
            drawAvatar(canvas, from + 1, fraction);
        }

        namePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        usernamePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        drawText(canvas, from, 1f - fraction);
        if (fraction > 0) {
            drawText(canvas, from + 1, fraction);
        }

        final float dividerLeft = dp(TEXT_LEFT + 12) + textWidth;
        paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), 0.3f));
        canvas.drawRect(dividerLeft, dp(14), dividerLeft + dp(1), height - dp(14), paint);

        SwitcherDots.draw(canvas, dividerLeft + dp(1 + 10 + 2), height / 2f, position, count, 1f,
                Theme.getColor(Theme.key_featuredStickers_addButton),
                Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), 0.5f));
    }

    private void drawAvatar(Canvas canvas, int index, float alpha) {
        final ImageReceiver avatar = avatars[index];
        final float top = (getHeight() - dp(AVATAR)) / 2f;
        avatar.setImageCoords(dp(MARGIN), top, dp(AVATAR), dp(AVATAR));
        avatar.setAlpha(alpha);
        avatar.draw(canvas);

        if (unread[index]) {
            final float cx = dp(MARGIN + AVATAR - 5);
            final float cy = top + dp(AVATAR - 5);
            paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), alpha));
            canvas.drawCircle(cx, cy, dp(7), paint);
            paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_telegram_color), alpha));
            canvas.drawCircle(cx, cy, dp(5), paint);
        }
    }

    private void drawText(Canvas canvas, int index, float alpha) {
        final StaticLayout name = names[index];
        final StaticLayout username = usernames[index];
        final float height = name.getHeight() + (username != null ? username.getHeight() : 0);
        canvas.saveLayerAlpha(dp(TEXT_LEFT), 0, dp(TEXT_LEFT) + textWidth, getHeight(), (int) (255 * alpha));
        canvas.translate(dp(TEXT_LEFT), (getHeight() - height) / 2f);
        name.draw(canvas);
        if (username != null) {
            canvas.translate(0, name.getHeight());
            username.draw(canvas);
        }
        canvas.restore();
    }
}
