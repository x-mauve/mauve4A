package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.aether.AetherApi;
import app.exteraless.aether.AetherConnector;
import app.exteraless.aether.AetherError;
import app.exteraless.aether.AetherFormat;
import app.exteraless.aether.AetherOverview;

/** What a message said before it was edited, in the app's popup next to the message. */
public final class AetherHistoryPopup implements View.OnAttachStateChangeListener {

    private static final float MAX_SCREEN_PART = 0.6f;
    private static final int LEAST_HEIGHT = 240;
    /** Shadows of the popup, and what the app leaves free at the bottom of the screen. */
    private static final int POPUP_PADDING = 16;
    private static final int BOTTOM_MARGIN = 16;
    /** Longer than the window needs to appear: a change of its size would break that. */
    private static final int OPENING = 200;
    /** As long as the message fades back into the chat. */
    private static final int CLOSING = 400;

    private final ChatActivity chat;
    private final ChatMessageCell cell;
    private final MessageObject message;
    private final AetherPopupPlace place;
    private final AetherHistoryView view;
    private final RectF bubble;
    private View chatView;
    private ItemOptions options;
    private long shownAt;
    private Runnable cancelLoading;
    private Runnable delayed;
    private ValueAnimator animator;
    private boolean closed;

    private AetherHistoryPopup(ChatActivity chat, ChatMessageCell cell, MessageObject message) {
        this.chat = chat;
        this.cell = cell;
        this.message = message;
        place = place(cell);
        view = new AetherHistoryView(chat.getContext(), chat.getResourceProvider(), place.maxHeight, this::load);
        bubble = new RectF(0, 0, cell.getWidth(), cell.getHeight());
    }

    /**
     * @param cell    the popup stands next to it
     * @param message whose history it is. In an album it may belong to another cell
     */
    public static void show(ChatActivity chat, ChatMessageCell cell, MessageObject message) {
        if (chat.getParentActivity() != null && chat.getFragmentView() != null && cell.isAttachedToWindow()) {
            new AetherHistoryPopup(chat, cell, message).show();
        }
    }

    private static AetherPopupPlace place(ChatMessageCell cell) {
        Rect visible = new Rect();
        cell.getWindowVisibleDisplayFrame(visible);
        // The frame leaves out the keyboard, but not always the bars of the system
        int top = Math.max(visible.top, AndroidUtilities.statusBarHeight);
        int bottom = Math.min(visible.bottom, AndroidUtilities.displaySize.y - AndroidUtilities.navigationBarHeight);
        int[] location = new int[2];
        cell.getLocationOnScreen(location);
        return AetherPopupPlace.of((int) (AndroidUtilities.displaySize.y * MAX_SCREEN_PART), dp(LEAST_HEIGHT),
                location[1] - top - dp(POPUP_PADDING),
                bottom - location[1] - cell.getHeight() - dp(POPUP_PADDING + BOTTOM_MARGIN));
    }

    private void show() {
        // What is in memory comes before the popup is shown
        load();
        // Without bounds the cell leaves out the background that the list draws for it
        cell.setScrimBlockBounds(bubble);
        chatView = chat.getFragmentView();
        chatView.addOnAttachStateChangeListener(this);
        options = ItemOptions.makeOptions(chat, cell, false, true)
                .addView(view, LayoutHelper.createLinear(AetherHistoryView.WIDTH, LayoutHelper.WRAP_CONTENT))
                .setGravity(message.isOutOwner() ? Gravity.RIGHT : Gravity.LEFT)
                .forceTop(place.above)
                .allowCenter(true)
                // The menu is still open here, so a new snapshot of the screen would have it too
                .setBackdrop(chat.copyScrimBlurBitmap())
                .setScrimOffsetY(chat.getScrimOffsetY())
                .setOnDismiss(this::onClosed)
                .show();
        shownAt = SystemClock.elapsedRealtime();
        if (!options.isShown()) {
            onClosed();
        }
    }

    private void load() {
        cancelLoading = AetherConnector.loadHistory(chat.getCurrentAccount(), message.getDialogId(), message.getId(),
                message.messageOwner.edit_date, this::onLoaded);
    }

    private void onLoaded(AetherApi.Result<AetherApi.History> result) {
        if (closed) {
            return;
        }
        if (options == null) {
            bind(result);
            return;
        }
        long wait = shownAt + OPENING - SystemClock.elapsedRealtime();
        if (wait > 0) {
            AndroidUtilities.runOnUIThread(delayed = () -> onLoaded(result), wait);
        } else if (!result.isSuccessful() && result.error.kind == AetherError.Kind.PLAN_REQUIRED) {
            options.dismiss();
            showPlan(result.error);
        } else {
            resize(() -> bind(result));
        }
    }

    private void bind(AetherApi.Result<AetherApi.History> result) {
        if (result.isSuccessful()) {
            view.showHistory(result.value, AetherConnector.overview(chat.getCurrentAccount()));
        } else if (result.error.kind == AetherError.Kind.NOT_FOUND) {
            view.showNothing();
        } else {
            view.showError();
        }
    }

    private void showPlan(AetherError error) {
        AetherOverview overview = AetherConnector.overview(chat.getCurrentAccount());
        AetherPlanBulletin.show(chat, error.tier == null || error.tier.isEmpty() ? getString(R.string.OEAetherOtherPlans)
                        : formatString(R.string.OEAetherHistoryAvailableFrom, AetherFormat.planName(error.tier)),
                error.link != null ? error.link : overview != null ? overview.links.store : null);
    }

    /** The window takes its new size and place at once, and what is seen of it grows to them. */
    private void resize(Runnable change) {
        ActionBarPopupWindow.ActionBarPopupWindowLayout layout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) options.getLayout();
        if (animator != null) {
            animator.end();
        }
        int oldHeight = layout.getHeight();
        float oldTop = options.getOffsetY();
        change.run();
        options.reposition();
        int newHeight = layout.getMeasuredHeight();
        if (oldHeight == 0 || newHeight == 0) {
            return;
        }
        float part = Math.min(1f, oldHeight / (float) newHeight);
        float shift = oldTop - options.getOffsetY();
        layout.clipChildren = true;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            layout.setBackScaleY(AndroidUtilities.lerp(part, 1f, progress));
            layout.setTranslationY(shift * (1f - progress));
            view.setContentAlpha(progress);
        });
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.setDuration(320);
        // The first frame must have the old size already
        layout.setBackScaleY(part);
        layout.setTranslationY(shift);
        view.setContentAlpha(0f);
        animator.start();
    }

    private void onClosed() {
        closed = true;
        cancelLoading.run();
        if (delayed != null) {
            AndroidUtilities.cancelRunOnUIThread(delayed);
        }
        if (animator != null) {
            // The popup moves by itself while it closes
            animator.cancel();
        }
        chatView.removeOnAttachStateChangeListener(this);
        AndroidUtilities.runOnUIThread(() -> {
            // Another popup may have taken the cell meanwhile
            if (cell.getScrimBlockBounds() == bubble) {
                cell.setScrimBlockBounds(null);
            }
        }, CLOSING);
    }

    @Override
    public void onViewAttachedToWindow(View v) {
    }

    /** The chat was closed under the popup, for example by a notification of another one. */
    @Override
    public void onViewDetachedFromWindow(View v) {
        options.dismiss();
    }
}
