package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.view.View;

import org.telegram.messenger.ImageReceiver;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * The account switcher of one profile tab: draws the avatar with its ring and dots.
 */
public final class AccountSwitcherController {

    private static final float AVATAR_DP = 30;
    private static final float REST_STRENGTH = 0.55f;

    private static final int IDLE = 0;
    private static final int DRAGGING = 1;
    private static final int SETTLING = 2;

    private final View tab;
    private final AnimatedFloat strength;

    private List<Integer> accounts = new ArrayList<>();
    private ImageReceiver[] avatars = new ImageReceiver[0];
    private SwitcherRing[] rings = new SwitcherRing[0];
    private int[] colors = new int[0];
    private boolean attached;

    private int start;
    private float position;
    private int state = IDLE;

    public AccountSwitcherController(View tab) {
        this.tab = tab;
        strength = new AnimatedFloat(tab, 0, 200, CubicBezierInterpolator.EASE_OUT);
    }

    /** Reads the accounts anew. Does nothing in the middle of a swipe. */
    public void reload(int currentAccount) {
        if (state != IDLE) {
            return;
        }
        detachAvatars();
        accounts = AccountSwitcher.accounts();
        final int count = accounts.size();
        avatars = new ImageReceiver[count];
        rings = new SwitcherRing[count];
        colors = new int[count];
        for (int i = 0; i < count; i++) {
            final int account = accounts.get(i);
            final TLRPC.User user = AccountSwitcher.user(account);
            final AvatarDrawable drawable = new AvatarDrawable();
            drawable.setInfo(account, user);
            avatars[i] = new ImageReceiver(tab);
            avatars[i].setCurrentAccount(account);
            avatars[i].setRoundRadius(dp(AVATAR_DP / 2f));
            avatars[i].setForUserOrChat(user, drawable);
            rings[i] = new SwitcherRing();
            colors[i] = AccountSwitcher.color(account);
        }
        start = Math.max(0, accounts.indexOf(currentAccount));
        position = start;
        if (attached) {
            attachAvatars();
        }
        tab.invalidate();
    }

    public void onAttached() {
        attached = true;
        attachAvatars();
    }

    public void onDetached() {
        attached = false;
        state = IDLE;
        position = start;
        detachAvatars();
    }

    private void attachAvatars() {
        for (ImageReceiver avatar : avatars) {
            avatar.onAttachedToWindow();
        }
    }

    private void detachAvatars() {
        for (ImageReceiver avatar : avatars) {
            avatar.onDetachedFromWindow();
        }
    }

    /** Draws the avatar, centered at the given point, with its ring and the dots to the right. */
    public void draw(Canvas canvas, float cx, float cy) {
        final int count = avatars.length;
        if (count == 0) {
            return;
        }
        final float within = Math.max(0, Math.min(count - 1, position));
        final int from = (int) within;
        final float fraction = within - from;
        final float radius = dp(AVATAR_DP / 2f);

        rings[from].draw(canvas, cx, cy, radius, colors[from]);
        drawAvatar(canvas, from, cx, cy, 1f);
        if (fraction > 0) {
            rings[from + 1].draw(canvas, cx, cy, radius, colors[from + 1], fraction);
            drawAvatar(canvas, from + 1, cx, cy, fraction);
        }

        SwitcherDots.draw(canvas, cx + SwitcherRing.outerRadius(radius) + dp(5), cy, position, count,
                strength.set(state == IDLE ? REST_STRENGTH : 1f),
                Theme.getColor(Theme.key_featuredStickers_addButton),
                Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), 0.5f));
    }

    private void drawAvatar(Canvas canvas, int index, float cx, float cy, float alpha) {
        final float size = dp(AVATAR_DP);
        avatars[index].setImageCoords(cx - size / 2f, cy - size / 2f, size, size);
        avatars[index].setAlpha(alpha);
        avatars[index].draw(canvas);
    }
}
