package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.MainTabsLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * The account switcher of one profile tab: follows the vertical swipe, draws the avatar with its ring and dots,
 * and reports the account to switch to once the finger lifts. Switching rebuilds the whole screen, so it can't
 * happen while the finger still moves.
 */
public final class AccountSwitcherController implements MainTabsLayout.DragHandler {

    private static final float AVATAR_DP = 30;
    private static final float REST_STRENGTH = 0.55f;
    private static final float SPRING_STIFFNESS = 500;
    private static final float SPRING_DAMPING = 0.6f;
    // the spring stops within a pixel or so of its range
    private static final float SPRING_RANGE = 1000;

    private static final int IDLE = 0;
    private static final int DRAGGING = 1;
    private static final int SETTLING = 2;

    private final View tab;
    private final IntConsumer onSwitch;
    private final Utilities.Callback<Float> onSwipe;
    private final AnimatedFloat strength;

    private List<Integer> accounts = new ArrayList<>();
    private ImageReceiver[] avatars = new ImageReceiver[0];
    private SwitcherRing[] rings = new SwitcherRing[0];
    private int[] colors = new int[0];
    private boolean attached;

    private int start;
    private float position;
    // of the page, see SwitcherPosition.pull
    private float pull;
    private int nearest;
    private int state = IDLE;
    // the page has a transition of its own then
    private boolean arriving;
    private SpringAnimation spring;
    private AccountSwitcherCard card;

    // the current touch gesture
    private boolean tracking;
    private boolean owning;
    private float downX;
    private float downY;
    private float dragStartY;
    private VelocityTracker velocity;

    /** {@code onSwipe} gets the pull of the page on every movement, see {@link SwitcherPosition#pull}. */
    public AccountSwitcherController(View tab, IntConsumer onSwitch, Utilities.Callback<Float> onSwipe) {
        this.tab = tab;
        this.onSwitch = onSwitch;
        this.onSwipe = onSwipe;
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
        nearest = start;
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
        stopSpring();
        releaseCard();
        finishGesture();
        if (state != IDLE && !arriving) {
            onSwipe.run(0f);
        }
        arriving = false;
        state = IDLE;
        position = start;
        pull = 0;
        nearest = start;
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

    /** A long press opened the account menu: the same touch must not become a swipe. */
    public void onLongPress() {
        if (state == IDLE) {
            tracking = false;
        }
    }

    @Override
    public boolean onDrag(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                finishGesture();
                // the page can be caught on its way back
                tracking = (state == IDLE || spring != null && !arriving) && accounts.size() > 1;
                if (tracking) {
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    velocity = VelocityTracker.obtain();
                    velocity.addMovement(ev);
                }
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking = false;
                if (state == DRAGGING) {
                    settle(start);
                }
                return owning;
            case MotionEvent.ACTION_MOVE:
                if (velocity != null) {
                    velocity.addMovement(ev);
                }
                if (state == DRAGGING) {
                    drag(ev.getRawY());
                } else if (tracking) {
                    checkDragStart(ev.getRawX(), ev.getRawY());
                }
                return owning;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                final boolean owned = owning;
                if (state == DRAGGING) {
                    settle(ev.getActionMasked() == MotionEvent.ACTION_UP ? releaseTarget(ev) : start);
                }
                finishGesture();
                return owned;
            }
            default:
                return owning;
        }
    }

    private void checkDragStart(float x, float y) {
        final float dx = Math.abs(x - downX);
        final float dy = Math.abs(y - downY);
        final int slop = ViewConfiguration.get(tab.getContext()).getScaledTouchSlop();
        if (dy > slop && dy > dx) {
            stopSpring();
            tracking = false;
            owning = true;
            state = DRAGGING;
            dragStartY = y;
            card = AccountSwitcherCard.show(tab, accounts, position);
            tab.invalidate();
        } else if (dx > slop) {
            // a horizontal move stays one
            tracking = false;
        }
    }

    private void drag(float y) {
        final float dragUp = (dragStartY - y) / AndroidUtilities.density;
        setPosition(SwitcherPosition.at(start, dragUp, accounts.size()), SwitcherPosition.pull(start, dragUp, accounts.size()));
        tick(SwitcherPosition.clamp(Math.round(position), accounts.size()));
    }

    private int releaseTarget(MotionEvent ev) {
        float velocityUp = 0;
        if (velocity != null) {
            velocity.addMovement(ev);
            velocity.computeCurrentVelocity(1000);
            velocityUp = -velocity.getYVelocity() / AndroidUtilities.density;
        }
        final int target = SwitcherPosition.target(start, position, velocityUp, accounts.size());
        // a fling reaches an account the finger never did
        tick(target);
        return target;
    }

    private void tick(int account) {
        if (nearest == account) {
            return;
        }
        nearest = account;
        if (!NekoConfig.disableVibration.Bool()) {
            tab.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        }
    }

    private void setPosition(float value, float pullValue) {
        position = value;
        pull = pullValue;
        if (card != null) {
            card.setPosition(value);
        }
        if (!arriving) {
            onSwipe.run(pullValue);
        }
        tab.invalidate();
    }

    /** How far the swipe is from the current account, in accounts. */
    public float getSwipe() {
        return position - start;
    }

    /** How far the page is pulled, see {@link SwitcherPosition#pull}. */
    public float getPull() {
        return pull;
    }

    /** Goes on with a swipe that began at the given account's previous screen. */
    public void arrive(float swipe) {
        if (state != IDLE || accounts.isEmpty()) {
            return;
        }
        arriving = true;
        position = Math.max(0, Math.min(accounts.size() - 1, start + swipe));
        settle(start);
    }

    private void settle(int target) {
        state = SETTLING;
        if (card != null) {
            card.release();
        }
        if (target != start) {
            // the switch itself takes time, so it can't wait for an animation; the next screen finishes the movement
            if (card != null) {
                card.settle(target);
            }
            // not from inside the touch event, whose views the switch removes
            tab.post(() -> {
                if (!attached || state != SETTLING) {
                    return;
                }
                onSwitch.accept(accounts.get(target));
                if (attached && state == SETTLING) {
                    // refused
                    settle(start);
                }
            });
            return;
        }
        final float fromPosition = position;
        final float fromPull = pull;
        spring = new SpringAnimation(new FloatValueHolder(SPRING_RANGE));
        spring.setSpring(new SpringForce(0).setStiffness(SPRING_STIFFNESS).setDampingRatio(SPRING_DAMPING));
        spring.addUpdateListener((animation, value, velocity) -> {
            final float left = value / SPRING_RANGE;
            setPosition(target + (fromPosition - target) * left, fromPull * left);
        });
        spring.addEndListener((animation, canceled, value, velocity) -> {
            if (spring != animation) {
                return;
            }
            spring = null;
            setPosition(target, 0);
            card = null;
            state = IDLE;
            arriving = false;
            nearest = target;
            tab.invalidate();
        });
        spring.start();
    }

    private void stopSpring() {
        if (spring != null) {
            final SpringAnimation stopped = spring;
            // its end listener must not touch a new state
            spring = null;
            stopped.cancel();
        }
    }

    private void releaseCard() {
        if (card != null) {
            card.release();
            card = null;
        }
    }

    private void finishGesture() {
        tracking = false;
        owning = false;
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }
}
