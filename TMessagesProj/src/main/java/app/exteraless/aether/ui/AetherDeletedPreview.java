package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.BackgroundGradientDrawable;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable;

import java.util.Calendar;

/** A few messages on the person's own wallpaper, the one in the middle deleted. Can't be tapped. */
@SuppressLint("ViewConstructor")
final class AetherDeletedPreview extends LinearLayout {

    private static final int MIN_HEIGHT = 212;

    private final Theme.ResourcesProvider resourcesProvider;
    private final int account;
    private final ChatMessageCell[] cells = new ChatMessageCell[3];
    private BackgroundGradientDrawable.Disposable gradientDisposable;
    private Drawable wallpaper;

    AetherDeletedPreview(Context context, Theme.ResourcesProvider resourcesProvider, int account) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.account = account;
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(MIN_HEIGHT));
        setPadding(0, dp(12), 0, dp(12));
        // The rows below say what each setting does
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        for (int i = 0; i < cells.length; i++) {
            ChatMessageCell cell = cells[i] = new ChatMessageCell(context, account, false, null, resourcesProvider);
            cell.setDelegate(new ChatMessageCell.ChatMessageCellDelegate() {
                @Override
                public boolean canPerformActions() {
                    return false;
                }
            });
            cell.isChat = false;
            cell.setFullyDraw(true);
            addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, i == 0 ? 0 : 3, 0, 0));
        }
        update();
    }

    /** Shows the messages as they look now. */
    void update() {
        show(0, R.string.OEAetherPreviewQuestion, false, false);
        show(1, R.string.OEAetherPreviewAnswer, false, true);
        show(2, R.string.OEAetherPreviewReaction, true, false);
        invalidate();
    }

    private void show(int index, int text, boolean out, boolean deleted) {
        long selfId = UserConfig.getInstance(account).getClientUserId();
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.id = index + 1;
        message.message = getString(text);
        message.date = time(30 + index);
        message.dialog_id = 1;
        message.flags = TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
        message.media = new TLRPC.TL_messageMediaEmpty();
        message.out = out;
        message.from_id = new TLRPC.TL_peerUser();
        message.from_id.user_id = out ? selfId : 0;
        message.peer_id = new TLRPC.TL_peerUser();
        message.peer_id.user_id = out ? 0 : selfId;
        message.ayuDeleted = deleted;
        MessageObject object = new MessageObject(account, message, true, false);
        object.setIsRead();
        object.resetLayout();
        // The cell would take an equal message for the one it shows
        object.forceUpdate = true;
        cells[index].setMessageObject(object, null, false, false, false);
        cells[index].requestLayout();
    }

    /** Today at half past six in the evening. */
    private static int time(int minutes) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 18);
        calendar.set(Calendar.MINUTE, minutes);
        calendar.set(Calendar.SECOND, 0);
        return (int) (calendar.getTimeInMillis() / 1000);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return true;
    }

    @Override
    protected void dispatchSetPressed(boolean pressed) {
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Drawable drawable = SharedConfig.compactMode ? new ColorDrawable(Theme.getColor(Theme.key_chat_compact_background, resourcesProvider))
                : Theme.getCachedWallpaperNonBlocking();
        if (drawable == null) {
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider));
            invalidate();
            return;
        }
        if (drawable != wallpaper) {
            wallpaper = drawable;
            disposeGradient();
        }
        drawable.setAlpha(255);
        int width = getWidth();
        int height = getHeight();
        if (drawable instanceof BackgroundGradientDrawable) {
            drawable.setBounds(0, 0, width, height);
            gradientDisposable = ((BackgroundGradientDrawable) drawable).drawExactBoundsSize(canvas, this);
        } else if (drawable instanceof ColorDrawable || drawable instanceof GradientDrawable || drawable instanceof MotionBackgroundDrawable) {
            drawable.setBounds(0, 0, width, height);
            drawable.draw(canvas);
        } else if (drawable instanceof BitmapDrawable) {
            canvas.save();
            canvas.clipRect(0, 0, width, height);
            if (((BitmapDrawable) drawable).getTileModeX() == Shader.TileMode.REPEAT) {
                float scale = 2f / AndroidUtilities.density;
                canvas.scale(scale, scale);
                drawable.setBounds(0, 0, (int) Math.ceil(width / scale), (int) Math.ceil(height / scale));
            } else {
                float scale = Math.max(width / (float) drawable.getIntrinsicWidth(), height / (float) drawable.getIntrinsicHeight());
                int scaledWidth = (int) Math.ceil(drawable.getIntrinsicWidth() * scale);
                int scaledHeight = (int) Math.ceil(drawable.getIntrinsicHeight() * scale);
                int left = (width - scaledWidth) / 2;
                int top = (height - scaledHeight) / 2;
                drawable.setBounds(left, top, left + scaledWidth, top + scaledHeight);
            }
            drawable.draw(canvas);
            canvas.restore();
        }
    }

    private void disposeGradient() {
        if (gradientDisposable != null) {
            gradientDisposable.dispose();
            gradientDisposable = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        disposeGradient();
    }
}
