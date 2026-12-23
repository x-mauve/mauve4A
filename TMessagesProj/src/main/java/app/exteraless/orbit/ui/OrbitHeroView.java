package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.appearance.AppearanceConfig;

/** The top card of the Orbit page: whose account it is, what state Orbit is in, and rings around the corner. */
public class OrbitHeroView extends FrameLayout implements Theme.Colorable {

    public enum Look {
        /** Not connected yet: both rings are dashed. */
        DETACHED(296),
        /** Out of reach: dashed rings, and everything is gray. */
        MUTED(296),
        /** Waiting for a choice: the cloud is outlined and carries a red mark. */
        ATTENTION(296),
        /** The cloud is filled. */
        SAVED(236);

        final int minHeight;

        Look(int minHeight) {
            this.minHeight = minHeight;
        }
    }

    private static final int OUTER_RADIUS = 190;
    private static final int INNER_RADIUS = 124;
    /** Where the lowest circle ends. The text never goes higher. */
    private static final int DECORATION_BOTTOM = 124;

    private final Theme.ResourcesProvider resourcesProvider;
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final BackupImageView avatarView;
    private final TextView nameView;
    private final TextView statusView;
    private final TextView titleView;
    private final TextView subtitleView;

    private final Paint outerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cloudRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint softPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint markTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Drawable icon;
    private int iconRes;
    private final Drawable lockIcon;
    private Look look = Look.DETACHED;
    private boolean opens;

    public OrbitHeroView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);

        // The list doesn't clip its rows, and the corner circle would stick out of the rounded card
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int radius = dp(AppearanceConfig.sectionRadius());
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + radius, radius);
            }
        });

        outerRingPaint.setStyle(Paint.Style.STROKE);
        outerRingPaint.setStrokeWidth(dpf2(1.5f));
        outerRingPaint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));
        innerRingPaint.setStyle(Paint.Style.STROKE);
        innerRingPaint.setStrokeWidth(dp(2));
        cloudRingPaint.setStyle(Paint.Style.STROKE);
        cloudRingPaint.setStrokeWidth(dp(2));
        markTextPaint.setTextSize(dp(13));
        markTextPaint.setTypeface(AndroidUtilities.bold());
        markTextPaint.setTextAlign(Paint.Align.CENTER);
        lockIcon = ContextCompat.getDrawable(context, R.drawable.orbit_lock_24).mutate();

        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        avatarView = new BackupImageView(context);
        avatarView.setRoundRadius(dp(18));
        addView(avatarView, LayoutHelper.createFrame(36, 36, side | Gravity.TOP, 20, 20, 20, 0));

        LinearLayout account = new LinearLayout(context);
        account.setOrientation(LinearLayout.VERTICAL);
        account.setGravity(Gravity.CENTER_VERTICAL);
        nameView = createLine(context, 14);
        nameView.setTypeface(AndroidUtilities.bold());
        account.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        statusView = createLine(context, 14);
        account.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        // Ends before the inner ring
        int ring = INNER_RADIUS + 8;
        addView(account, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP, rtl ? ring : 66, 20, rtl ? 66 : ring, 0));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 28);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(side);
        texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        subtitleView.setGravity(side);
        subtitleView.setLineSpacing(dp(2), 1f);
        texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 20, DECORATION_BOTTOM, 20, 20));

        setIcon(R.drawable.orbit_cloud_24);
        setLook(Look.DETACHED);
    }

    private static TextView createLine(Context context, int size) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setIncludeFontPadding(false);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        return view;
    }

    public void setAccount(TLRPC.User user, CharSequence status) {
        avatarDrawable.setInfo(user);
        avatarView.setForUserOrChat(user, avatarDrawable);
        nameView.setText(UserObject.getUserName(user));
        statusView.setText(status);
    }

    public void setTexts(CharSequence title, CharSequence subtitle) {
        if (isAttachedToWindow()) {
            if (!TextUtils.equals(titleView.getContentDescription(), title)) {
                fadeIn(titleView);
            }
            if (!TextUtils.equals(subtitleView.getText(), subtitle)) {
                fadeIn(subtitleView);
            }
        }
        if (opens) {
            SpannableStringBuilder text = new SpannableStringBuilder(title).append("\u00A0i");
            ColoredImageSpan arrow = new ColoredImageSpan(LocaleController.isRTL ? R.drawable.attach_arrow_left : R.drawable.attach_arrow_right, ColoredImageSpan.ALIGN_CENTER);
            arrow.setColorKey(Theme.key_windowBackgroundWhiteGrayText2);
            text.setSpan(arrow, text.length() - 1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            titleView.setText(text);
        } else {
            titleView.setText(title);
        }
        titleView.setContentDescription(title);
        subtitleView.setText(subtitle);
        subtitleView.setVisibility(TextUtils.isEmpty(subtitle) ? GONE : VISIBLE);
    }

    private static void fadeIn(View view) {
        view.animate().cancel();
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(220).setInterpolator(CubicBezierInterpolator.EASE_OUT).start();
    }

    /** The card opens a screen, and the arrow after the title says so. Null for a card that only tells something. */
    public void setOnOpen(Runnable onOpen) {
        if (opens != (onOpen != null)) {
            opens = onOpen != null;
            updateColors();
        }
        setOnClickListener(opens ? v -> onOpen.run() : null);
        setClickable(opens);
    }

    /** What the big circle shows, a cloud from the start. */
    public void setIcon(int res) {
        if (iconRes != res) {
            iconRes = res;
            icon = ContextCompat.getDrawable(getContext(), res).mutate();
            updateColors();
        }
    }

    public void setLook(Look look) {
        this.look = look;
        setMinimumHeight(dp(look.minHeight));
        innerRingPaint.setPathEffect(look == Look.DETACHED || look == Look.MUTED ? new DashPathEffect(new float[]{dp(6), dp(5)}, 0) : null);
        updateColors();
    }

    @Override
    public void updateColors() {
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        int card = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        int muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        boolean gray = look == Look.MUTED;
        int ring = gray ? ColorUtils.blendARGB(card, muted, 0.35f)
                : ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider), accent, 0.30f);
        cardPaint.setColor(card);
        accentPaint.setColor(accent);
        softPaint.setColor(ColorUtils.blendARGB(card, gray ? muted : accent, 0.12f));
        mutedPaint.setColor(ColorUtils.blendARGB(card, muted, 0.18f));
        outerRingPaint.setColor(ring);
        innerRingPaint.setColor(ring);
        cloudRingPaint.setColor(look == Look.ATTENTION ? accent : ring);
        markPaint.setColor(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider));
        // Dark themes have a light red, where white would be hard to read
        markTextPaint.setColor(card);
        PorterDuffColorFilter filter = new PorterDuffColorFilter(gray ? muted : accent, PorterDuff.Mode.SRC_IN);
        icon.setColorFilter(look == Look.SAVED ? new PorterDuffColorFilter(
                Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider), PorterDuff.Mode.SRC_IN) : filter);
        lockIcon.setColorFilter(filter);
        nameView.setTextColor(text);
        statusView.setTextColor(muted);
        titleView.setTextColor(text);
        subtitleView.setTextColor(muted);
        setForeground(opens ? Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_ALL) : null);
        invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_featuredStickers_buttonText);
        colors.add(Theme.key_windowBackgroundWhite);
        colors.add(Theme.key_listSelector);
        colors.add(Theme.key_windowBackgroundGray);
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
        colors.add(Theme.key_text_RedRegular);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float corner = fromCorner(0);
        canvas.drawCircle(corner, 0, dp(OUTER_RADIUS) - outerRingPaint.getStrokeWidth() / 2, outerRingPaint);
        canvas.drawCircle(corner, 0, dp(INNER_RADIUS) - innerRingPaint.getStrokeWidth() / 2, innerRingPaint);
        canvas.drawCircle(corner, 0, dp(64), softPaint);

        float x = fromCorner(88);
        float y = dp(88);
        canvas.drawCircle(x, y, dp(29), cardPaint);
        if (look == Look.SAVED) {
            canvas.drawCircle(x, y, dp(24), accentPaint);
        } else if (look == Look.MUTED) {
            canvas.drawCircle(x, y, dp(24), mutedPaint);
        } else {
            canvas.drawCircle(x, y, dp(23), cloudRingPaint);
        }
        drawIcon(canvas, icon, x, y, 24);
        if (look == Look.ATTENTION) {
            x = fromCorner(69);
            y = dp(69);
            canvas.drawCircle(x, y, dp(10), markPaint);
            canvas.drawText("!", x, y - (markTextPaint.ascent() + markTextPaint.descent()) / 2, markTextPaint);
        }

        x = fromCorner(164);
        y = dp(98);
        canvas.drawCircle(x, y, dp(20), cardPaint);
        canvas.drawCircle(x, y, dp(16), softPaint);
        drawIcon(canvas, lockIcon, x, y, 17);
    }

    /** The decoration sits in the corner opposite to the avatar. */
    private float fromCorner(int distance) {
        return LocaleController.isRTL ? dp(distance) : getWidth() - dp(distance);
    }

    private static void drawIcon(Canvas canvas, Drawable icon, float x, float y, int size) {
        int half = dp(size) / 2;
        icon.setBounds((int) x - half, (int) y - half, (int) x + half, (int) y + half);
        icon.draw(canvas);
    }
}
