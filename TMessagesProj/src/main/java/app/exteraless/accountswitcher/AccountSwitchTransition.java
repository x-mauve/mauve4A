package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;

import app.exteraless.appearance.AppearanceConfig;

/**
 * Replaces the page of one account with that of another in the manner of Predictive Back. During the swipe the page
 * shrinks a little and leans along it. After the switch a picture of the old page leaves the same way, and the new
 * page comes from the opposite side and grows to the full size. The navigation bar above the pages stays still.
 */
public final class AccountSwitchTransition {

    private static final long DURATION_MS = 400;
    // a slower frame pauses the pages instead of making them jump
    private static final long MAX_FRAME_MS = 32;
    // the pages stand still while the new screen is created, so they must not leave with a jump
    private static final Interpolator INTERPOLATOR = new CubicBezierInterpolator(0.3, 0.35, 0.15, 1);

    private static final float SHRUNK_SCALE = 0.9f;
    private static final int LEAN_DP = 32;
    private static final int CORNERS_DP = 28;
    private static final int BLUR_DP = 16;
    // the page is fully blurred well before the next account
    private static final float BLUR_SWIPE = 0.4f;

    private final Bitmap picture;
    private final int pageColor;
    // -1 when the pages move up, 1 when they move down
    private final int direction;
    // where the finger left the page, from -1 to 1 as in preview()
    private final float swipe;
    private boolean started;

    private AccountSwitchTransition(Bitmap picture, int pageColor, int direction, float swipe) {
        this.picture = picture;
        this.pageColor = pageColor;
        this.direction = direction;
        this.swipe = Math.max(-1, Math.min(1, swipe));
    }

    /** Takes a picture of the page before the switch. Null when the switch should not be animated. */
    @Nullable
    public static AccountSwitchTransition capture(View page, int pageColor, boolean up, float swipe) {
        // a TimeAnimator would ignore that animations are off in the system
        final boolean enabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
        if (!enabled || !SharedConfig.animationsEnabled() || page.getWidth() <= 0 || page.getHeight() <= 0) {
            return null;
        }
        try {
            return new AccountSwitchTransition(AndroidUtilities.snapshotView(page), pageColor, up ? -1 : 1, swipe);
        } catch (Throwable e) {
            // no memory for the picture, or a view that can't be drawn into one
            FileLog.e(e);
            return null;
        }
    }

    /** Shows how far the swipe pulled the page: 0 is a page at rest, 1 the limit on the way up, -1 on the way down. */
    public static void preview(FrameLayout content, View page, int pageColor, float swipe) {
        if (!SharedConfig.animationsEnabled()) {
            return;
        }
        final float shrink = Math.min(1, Math.abs(swipe));
        content.setBackground(null);
        if (shrink > 0) {
            content.setBackgroundColor(behindColor(pageColor));
        }
        shape(page, shrink, -Math.signum(swipe) * dp(LEAN_DP) * shrink);
        blur(page, blurOf(swipe));
    }

    /** Covers the new page and starts with its first frame. The views may be created again before that. */
    public void attach(FrameLayout content, View page) {
        if (started) {
            return;
        }
        final Overlay overlay = new Overlay(content.getContext(), content, page);
        content.addView(overlay, content.indexOfChild(page) + 1,
                LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
    }

    /** Whether the page is away from its place, by a swipe or after the switch. */
    public static boolean isMoving(@Nullable View page) {
        return page != null && page.getScaleX() != 1f;
    }

    /** Whether the view is the picture of the page of the previous account. */
    public static boolean isOldPage(View view) {
        return view instanceof Overlay;
    }

    // the shrunk page must stand out from what is behind it
    private static int behindColor(int pageColor) {
        final boolean dark = ColorUtils.calculateLuminance(pageColor) < 0.2f;
        return ColorUtils.blendARGB(pageColor, dark ? Color.WHITE : Color.BLACK, 0.1f);
    }

    private static boolean isBlurEnabled() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && AppearanceConfig.accountSwitcherBlur()
                && BlurredBackgroundProviderImpl.checkBlurEnabled(null);
    }

    private static float blurOf(float swipe) {
        return Math.min(1, Math.abs(swipe) / BLUR_SWIPE);
    }

    private static void blur(View page, float amount) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            page.setRenderEffect(isBlurEnabled() ? blurEffect(amount) : null);
        }
    }

    @Nullable
    @RequiresApi(Build.VERSION_CODES.S)
    private static RenderEffect blurEffect(float amount) {
        final float radius = dp(BLUR_DP) * amount;
        return radius < 1 ? null : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
    }

    private static void shape(View page, float shrink, float translationY) {
        final float scale = lerp(1f, SHRUNK_SCALE, shrink);
        page.setScaleX(scale);
        page.setScaleY(scale);
        page.setTranslationY(translationY);
        if (shrink <= 0) {
            page.setClipToOutline(false);
            page.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            return;
        }
        page.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(CORNERS_DP) * shrink);
            }
        });
        page.setClipToOutline(true);
    }

    @SuppressLint("ViewConstructor")
    private final class Overlay extends View implements ViewTreeObserver.OnPreDrawListener {

        private final FrameLayout content;
        private final View page;
        private final Drawable contentBackground;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // blurs the picture under its sharp corners; null without the blur
        @Nullable
        private RenderNode blurred;
        private TimeAnimator animator;
        private long elapsed;
        private float progress;

        Overlay(Context context, FrameLayout content, View page) {
            super(context);
            this.content = content;
            this.page = page;
            contentBackground = content.getBackground();
            content.setBackgroundColor(behindColor(pageColor));
            paint.setShader(new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isBlurEnabled()) {
                blurred = new RenderNode("oldPage");
                blurred.setPosition(0, 0, picture.getWidth(), picture.getHeight());
                blurred.setClipToOutline(true);
                blurred.beginRecording().drawBitmap(picture, 0, 0, null);
                blurred.endRecording();
            }
            setProgress(0);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            getViewTreeObserver().removeOnPreDrawListener(this);
            if (animator != null) {
                animator.cancel();
            }
        }

        @Override
        public boolean onPreDraw() {
            getViewTreeObserver().removeOnPreDrawListener(this);
            // the first frame of a new screen is slow, the animation must not lose its start to it
            postOnAnimation(this::start);
            return true;
        }

        private void start() {
            if (started || !isAttachedToWindow()) {
                return;
            }
            started = true;
            animator = new TimeAnimator();
            animator.setTimeListener((a, total, delta) -> {
                elapsed += Math.min(delta, MAX_FRAME_MS);
                setProgress(INTERPOLATOR.getInterpolation(Math.min(1f, (float) elapsed / DURATION_MS)));
                if (elapsed >= DURATION_MS) {
                    a.cancel();
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    shape(page, 0, 0);
                    blur(page, 0);
                    content.setBackground(contentBackground);
                    // not from inside a detach
                    content.post(() -> AndroidUtilities.removeFromParent(Overlay.this));
                }
            });
            animator.start();
        }

        private void setProgress(float progress) {
            this.progress = progress;
            shape(page, 1 - progress, -direction * picture.getHeight() * (1 - progress));
            blur(page, 1 - progress);
            invalidate();
            // the navigation bar blurs what is under it
            content.invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int width = picture.getWidth();
            final int height = picture.getHeight();
            // from where the swipe left the page
            final float shrink = lerp(Math.abs(swipe), 1f, progress);
            final float scale = lerp(1f, SHRUNK_SCALE, shrink);
            final float corners = dp(CORNERS_DP) * shrink;
            canvas.translate(0, -swipe * dp(LEAN_DP) + direction * height * progress);
            canvas.scale(scale, scale, width / 2f, height / 2f);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurred != null && canvas.isHardwareAccelerated()) {
                final Outline outline = new Outline();
                outline.setRoundRect(0, 0, width, height, corners);
                outline.setAlpha(1f);
                blurred.setOutline(outline);
                blurred.setRenderEffect(blurEffect(lerp(blurOf(swipe), 1f, progress)));
                canvas.drawRenderNode(blurred);
            } else {
                canvas.drawRoundRect(0, 0, width, height, corners, corners, paint);
            }
        }
    }
}
