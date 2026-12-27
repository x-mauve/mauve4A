package app.exteraless.appearance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/**
 * Places the open message menu above its message. The message is only drawn elsewhere, its cell
 * stays where it was. A message that doesn't fit under the menu scrolls in the space left there.
 */
public final class MessageMenuLayout {

    public final int popupY;
    public final int menuHeight;
    public final int viewportTop;
    public final int viewportBottom;
    public final int scrollRange;

    private final int shift;
    private int scroll;

    private MessageMenuLayout(int popupY, int menuHeight, int viewportBottom, int scrollRange, int shift, int scroll) {
        this.popupY = popupY;
        this.menuHeight = menuHeight;
        this.viewportTop = popupY + menuHeight;
        this.viewportBottom = viewportBottom;
        this.scrollRange = scrollRange;
        this.shift = shift;
        this.scroll = scroll;
    }

    /**
     * @param visibleTop where the chat list starts: a message that begins above it opens scrolled
     *                   to the part that was on the screen
     * @param minMenuHeight the menu may be cut down to this height to leave minMessageHeight
     *                      for the message
     * @return null if the menu and the message don't fit together
     */
    public static MessageMenuLayout create(int top, int bottom, int menuHeight, int messageTop, int messageBottom,
                                           int visibleTop, int minMenuHeight, int minMessageHeight) {
        final int messageHeight = messageBottom - messageTop;
        if (messageHeight <= 0) {
            return null;
        }
        final int fitMenuHeight = Math.min(menuHeight, bottom - top - Math.min(messageHeight, minMessageHeight));
        if (fitMenuHeight < Math.min(menuHeight, minMenuHeight)) {
            return null;
        }
        final int highest = top + fitMenuHeight;
        final int newTop = Math.max(highest, Math.min(messageTop, bottom - messageHeight));
        final int scrollRange = Math.max(0, newTop + messageHeight - bottom);
        final int scroll = messageTop < visibleTop ? clamp(newTop - messageTop, scrollRange) : 0;
        return new MessageMenuLayout(newTop - fitMenuHeight, fitMenuHeight, bottom, scrollRange, newTop - messageTop, scroll);
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }

    /** How far from its cell the message is drawn. */
    public float getOffset(float progress) {
        return (shift - scroll) * progress;
    }

    public int getScroll() {
        return scroll;
    }

    public boolean scrollBy(int dy) {
        final int newScroll = clamp(scroll + dy, scrollRange);
        if (newScroll == scroll) {
            return false;
        }
        scroll = newScroll;
        return true;
    }

    /** Dissolves the edges of the message that have more of it behind them. Needs a layer to draw into. */
    public static final class EdgeFade {

        private final Paint paint = new Paint();
        private final Matrix matrix = new Matrix();
        private final Shader shader = new LinearGradient(0, 0, 0, 1, 0xFF000000, 0, Shader.TileMode.CLAMP);
        private final int size;

        public EdgeFade(int size) {
            this.size = size;
            paint.setShader(shader);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        }

        public void draw(Canvas canvas, MessageMenuLayout layout, int width, float progress) {
            draw(canvas, width, layout.viewportTop, getHeight(layout.scroll), progress);
            draw(canvas, width, layout.viewportBottom, -getHeight(layout.scrollRange - layout.scroll), progress);
        }

        /** Grows with the hidden part: a fade that grew stronger instead would first show the cut and its corners. */
        private int getHeight(int hidden) {
            return Math.min(size, hidden * 2);
        }

        private void draw(Canvas canvas, int width, int edge, int height, float progress) {
            final int alpha = (int) (0xFF * progress);
            if (alpha <= 0 || height == 0) {
                return;
            }
            matrix.setScale(1, height);
            matrix.postTranslate(0, edge);
            shader.setLocalMatrix(matrix);
            paint.setAlpha(alpha);
            canvas.drawRect(0, Math.min(edge, edge + height), width, Math.max(edge, edge + height), paint);
        }
    }

    /** Scrolls the message with touches outside the menu and closes the menu on a tap there. */
    public static final class Scroller implements View.OnTouchListener, View.OnGenericMotionListener {

        private final MessageMenuLayout layout;
        private final Runnable onScroll;
        private final Runnable onTapOutside;
        private final OverScroller scroller;
        private final int touchSlop;
        private final int minVelocity;
        private final int maxVelocity;
        private final float wheelStep;

        private VelocityTracker velocityTracker;
        private boolean tracking;
        private boolean dragging;
        private float lastY;

        public Scroller(Context context, MessageMenuLayout layout, Runnable onScroll, Runnable onTapOutside) {
            this.layout = layout;
            this.onScroll = onScroll;
            this.onTapOutside = onTapOutside;
            scroller = new OverScroller(context);
            final ViewConfiguration configuration = ViewConfiguration.get(context);
            touchSlop = configuration.getScaledTouchSlop();
            minVelocity = configuration.getScaledMinimumFlingVelocity();
            maxVelocity = configuration.getScaledMaximumFlingVelocity();
            wheelStep = 64 * context.getResources().getDisplayMetrics().density;
        }

        /** Advances a fling, returns whether another frame is needed. */
        public boolean computeScroll() {
            if (!scroller.computeScrollOffset()) {
                return false;
            }
            layout.scrollBy(scroller.getCurrY() - layout.getScroll());
            return !scroller.isFinished();
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                final float x = event.getX();
                final float y = event.getY();
                tracking = x < 0 || y < 0 || x >= v.getWidth() || y >= v.getHeight();
                dragging = false;
                if (tracking) {
                    // a touch during a fling only stops it
                    dragging = !scroller.isFinished();
                    scroller.forceFinished(true);
                    lastY = y;
                    velocityTracker = VelocityTracker.obtain();
                }
            }
            if (!tracking) {
                return false;
            }
            velocityTracker.addMovement(event);
            if (action == MotionEvent.ACTION_MOVE) {
                final float dy = lastY - event.getY();
                if (dragging || Math.abs(dy) > touchSlop) {
                    dragging = true;
                    lastY = event.getY();
                    if (layout.scrollBy(Math.round(dy))) {
                        onScroll.run();
                    }
                }
            } else if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_POINTER_DOWN) {
                // the first pointer may have changed, don't jump to it
                lastY = event.getY(action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0 ? 1 : 0);
                velocityTracker.clear();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (action == MotionEvent.ACTION_UP) {
                    if (dragging) {
                        fling();
                    } else {
                        onTapOutside.run();
                    }
                }
                tracking = false;
                velocityTracker.recycle();
                velocityTracker = null;
            }
            return true;
        }

        private void fling() {
            velocityTracker.computeCurrentVelocity(1000, maxVelocity);
            final float velocity = velocityTracker.getYVelocity();
            if (layout.scrollRange > 0 && Math.abs(velocity) > minVelocity) {
                scroller.fling(0, layout.getScroll(), 0, (int) -velocity, 0, 0, 0, layout.scrollRange);
                onScroll.run();
            }
        }

        @Override
        public boolean onGenericMotion(View v, MotionEvent event) {
            if (event.getActionMasked() != MotionEvent.ACTION_SCROLL) {
                return false;
            }
            scroller.forceFinished(true);
            if (layout.scrollBy(Math.round(-event.getAxisValue(MotionEvent.AXIS_VSCROLL) * wheelStep))) {
                onScroll.run();
            }
            return true;
        }
    }
}
