package app.exteraless.privatechats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.PreviewBackgroundDrawable;
import app.exteraless.appearance.PreviewColors;

/** A still picture of how a private folder opens: its ID in the search and the folder found below. */
@SuppressLint("ViewConstructor")
public class PrivateChatsPreviewCell extends FrameLayout {

    private static final int PREVIEW_HEIGHT = 124;
    private static final int MARGIN = 21;

    public PrivateChatsPreviewCell(Context context) {
        super(context);
        setWillNotDraw(false);
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        // The info text below the actions says the same
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        final View preview = new Preview(context);
        preview.setBackground(new PreviewBackgroundDrawable());
        addView(preview, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, PREVIEW_HEIGHT,
                Gravity.TOP, MARGIN, MARGIN, MARGIN, MARGIN));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawLine(LocaleController.isRTL ? 0 : dp(MARGIN), getMeasuredHeight() - 1,
                getMeasuredWidth() - (LocaleController.isRTL ? dp(MARGIN) : 0), getMeasuredHeight() - 1,
                Theme.dividerPaint);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(PREVIEW_HEIGHT + 2 * MARGIN), MeasureSpec.EXACTLY));
    }

    private static final class Preview extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Drawable searchIcon;
        private final Drawable lockIcon;
        private final String id = getString(R.string.OEPrivateChatsId);

        private int searchColor;
        private int lockColor;

        Preview(Context context) {
            super(context);
            searchIcon = ContextCompat.getDrawable(context, R.drawable.msg_search).mutate();
            lockIcon = ContextCompat.getDrawable(context, R.drawable.msg_secret).mutate();
            textPaint.setTextSize(dp(15));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            drawSearch(canvas);
            drawFolder(canvas);
        }

        private void drawSearch(Canvas canvas) {
            paint.setColor(PreviewColors.getMockColor(false));
            setRect(dp(12), dp(12), getWidth() - dp(24), dp(36));
            canvas.drawRoundRect(rect, dp(18), dp(18), paint);

            final int iconColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
            if (searchColor != iconColor) {
                searchColor = iconColor;
                searchIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
            }
            drawIcon(canvas, searchIcon, dp(24), dp(20), dp(20));

            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            final float textStart = dp(52);
            final float textWidth = textPaint.measureText(id);
            canvas.drawText(id, LocaleController.isRTL ? getWidth() - textStart - textWidth : textStart,
                    dp(30) - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint);

            paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));
            setRect(textStart + textWidth + dp(2), dp(21), dp(2), dp(18));
            canvas.drawRect(rect, paint);
        }

        private void drawFolder(Canvas canvas) {
            final int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader);
            final int size = dp(44);
            final int top = getHeight() - dp(12) - size;
            paint.setColor(Theme.multAlpha(accent, 0.15f));
            setRect(dp(16), top, size, size);
            final float corners = AppearanceConfig.getAvatarCorners(size);
            canvas.drawRoundRect(rect, corners, corners, paint);

            if (lockColor != accent) {
                lockColor = accent;
                lockIcon.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
            }
            drawIcon(canvas, lockIcon, dp(16) + (size - dp(24)) / 2, top + (size - dp(24)) / 2, dp(24));

            final float lineStart = dp(16) + size + dp(12);
            final float center = top + size / 2f;
            final float maxWidth = getWidth() - lineStart - dp(16);
            paint.setColor(PreviewColors.getMockColor(true));
            setRect(lineStart, center - dp(12), Math.min(dp(96), maxWidth), dp(8));
            canvas.drawRoundRect(rect, dp(4), dp(4), paint);
            paint.setColor(PreviewColors.getMockColor(false));
            setRect(lineStart, center + dp(4), Math.min(dp(168), maxWidth), dp(8));
            canvas.drawRoundRect(rect, dp(4), dp(4), paint);
        }

        private void drawIcon(Canvas canvas, Drawable icon, int start, int top, int size) {
            final int left = LocaleController.isRTL ? getWidth() - start - size : start;
            icon.setBounds(left, top, left + size, top + size);
            icon.draw(canvas);
        }

        /** Measures [start] from the right edge in right-to-left layouts. */
        private void setRect(float start, float top, float width, float height) {
            final float left = LocaleController.isRTL ? getWidth() - start - width : start;
            rect.set(left, top, left + width, top + height);
        }
    }
}
