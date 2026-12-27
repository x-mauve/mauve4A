package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;

public class ChatScrimPopupContainerLayout extends LinearLayout {

    /** The background of the menu has wider shadows than the reactions, this makes their edges even. */
    private static final int REACTIONS_EDGE_MARGIN = 4;

    private ReactionsContainerLayout reactionsLayout;
    private ActionBarPopupWindow.ActionBarPopupWindowLayout popupWindowLayout;
    private View bottomView;
    private int maxHeight;
    private float popupLayoutLeftOffset;
    private float progressToSwipeBack;
    private float bottomViewYOffset;
    private float expandSize;
    private float bottomViewReactionsOffset;
    private int edgeGravity = Gravity.NO_GRAVITY;

    public ChatScrimPopupContainerLayout(Context context) {
        super(context);
        setOrientation(LinearLayout.VERTICAL);
    }

    /**
     * Keeps the menu and the reactions at the given side of the window, LEFT or RIGHT. Pages of the menu are
     * often wider than the menu itself, so the window alone can't be put at the edge of the screen.
     */
    public void setEdgeGravity(int gravity) {
        edgeGravity = gravity;
        if (popupWindowLayout != null) {
            stickToEdge(popupWindowLayout, 0);
            if (popupWindowLayout.getSwipeBack() != null) {
                popupWindowLayout.getSwipeBack().setStickToRight(gravity == Gravity.RIGHT);
            }
        }
        if (reactionsLayout != null) {
            stickToEdge(reactionsLayout, dp(REACTIONS_EDGE_MARGIN));
            reactionsLayout.setTailGravity(gravity == Gravity.RIGHT ? Gravity.LEFT : Gravity.RIGHT);
        }
        if (bottomView != null) {
            stickToEdge(bottomView, 0);
        }
        requestLayout();
    }

    private void stickToEdge(View view, int margin) {
        final LayoutParams params = (LayoutParams) view.getLayoutParams();
        params.gravity = edgeGravity;
        params.leftMargin = edgeGravity == Gravity.LEFT ? margin : 0;
        params.rightMargin = edgeGravity == Gravity.RIGHT ? margin : 0;
    }

    private View getMenuContainer() {
        return popupWindowLayout.getSwipeBack() != null ? popupWindowLayout.getSwipeBack().getChildAt(0) : popupWindowLayout.getChildAt(0);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        updateBottomViewPosition();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (maxHeight != 0) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
        }
        // the popup window is first measured with a narrower preferred width and only widened when content reports it's too small
        boolean tooSmall = false;
        if (popupWindowLayout != null && MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
            popupWindowLayout.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightMeasureSpec);
            final LayoutParams popupLayoutParams = (LayoutParams) popupWindowLayout.getLayoutParams();
            tooSmall = popupWindowLayout.getMeasuredWidth() + popupLayoutParams.leftMargin + popupLayoutParams.rightMargin > MeasureSpec.getSize(widthMeasureSpec);
        }
        if (reactionsLayout != null && popupWindowLayout != null) {
            reactionsLayout.getLayoutParams().width = LayoutHelper.WRAP_CONTENT;
            if (edgeGravity == Gravity.NO_GRAVITY) {
                ((LayoutParams) reactionsLayout.getLayoutParams()).rightMargin = 0;
            }
            popupLayoutLeftOffset = 0;
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);

            int maxWidth = reactionsLayout.getMeasuredWidth();
            if (popupWindowLayout.getSwipeBack() != null && popupWindowLayout.getSwipeBack().getMeasuredWidth() > maxWidth) {
                maxWidth = popupWindowLayout.getSwipeBack().getMeasuredWidth();
            }
            final LayoutParams popupLayoutParams = (LayoutParams) popupWindowLayout.getLayoutParams();
            final int popupWidth = popupWindowLayout.getMeasuredWidth() + popupLayoutParams.leftMargin + popupLayoutParams.rightMargin;
            if (popupWidth > maxWidth) {
                maxWidth = popupWidth;
            }
            if (edgeGravity != Gravity.NO_GRAVITY) {
                maxWidth = Math.max(maxWidth, reactionsLayout.getMeasuredWidth() + dp(REACTIONS_EDGE_MARGIN));
                if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    maxWidth = Math.min(maxWidth, MeasureSpec.getSize(widthMeasureSpec));
                }
            }
            if (reactionsLayout.showCustomEmojiReaction()) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.EXACTLY);
            }
            reactionsLayout.measureHint();

            int reactionsLayoutTotalWidth = reactionsLayout.getTotalWidth();
            View menuContainer = getMenuContainer();
            int maxReactionsLayoutWidth = menuContainer.getMeasuredWidth() + dp(16) + dp(16) + dp(36);
            int hintTextWidth = reactionsLayout.getHintTextWidth();
            if (hintTextWidth > maxReactionsLayoutWidth) {
                maxReactionsLayoutWidth = hintTextWidth;
            } else if (maxReactionsLayoutWidth > maxWidth) {
                maxReactionsLayoutWidth = maxWidth;
            }
            reactionsLayout.bigCircleOffset = dp(36);
            if (reactionsLayout.showCustomEmojiReaction()) {
                reactionsLayout.getLayoutParams().width = reactionsLayoutTotalWidth;
                reactionsLayout.bigCircleOffset = Math.max(reactionsLayoutTotalWidth - menuContainer.getMeasuredWidth() - dp(36), dp(36));
            } else if (reactionsLayoutTotalWidth > maxReactionsLayoutWidth) {
                int maxFullCount = ((maxReactionsLayoutWidth - dp(16)) / dp(36)) + 1;
                int newWidth = maxFullCount * dp(36) + dp(8);
                if (hintTextWidth + dp(24) > newWidth) {
                    newWidth = hintTextWidth + dp(24);
                }
                if (newWidth > reactionsLayoutTotalWidth || maxFullCount == reactionsLayout.getItemsCount()) {
                    newWidth = reactionsLayoutTotalWidth;
                }
                reactionsLayout.getLayoutParams().width = newWidth;
            } else {
                reactionsLayout.getLayoutParams().width = LayoutHelper.WRAP_CONTENT;
            }
            int widthDiff = 0;
            if (edgeGravity != Gravity.NO_GRAVITY) {
                updatePopupTranslation();
            } else if (reactionsLayout.getMeasuredWidth() != maxWidth || !reactionsLayout.showCustomEmojiReaction()) {
                if (popupWindowLayout.getSwipeBack() != null) {
                    widthDiff = popupWindowLayout.getSwipeBack().getMeasuredWidth() - popupWindowLayout.getSwipeBack().getChildAt(0).getMeasuredWidth();
                }
                if (reactionsLayout.getLayoutParams().width != LayoutHelper.WRAP_CONTENT && reactionsLayout.getLayoutParams().width + widthDiff > maxWidth) {
                    widthDiff = maxWidth - reactionsLayout.getLayoutParams().width + dp(8);
                }
                if (widthDiff < 0) {
                    widthDiff = 0;
                }
                ((LayoutParams) reactionsLayout.getLayoutParams()).rightMargin = widthDiff;
                popupLayoutLeftOffset = 0;
                updatePopupTranslation();
            } else {
                popupLayoutLeftOffset = (maxWidth - menuContainer.getMeasuredWidth()) * 0.25f;
                reactionsLayout.bigCircleOffset -= popupLayoutLeftOffset;
                if (reactionsLayout.bigCircleOffset < dp(36)) {
                    popupLayoutLeftOffset = 0;
                    reactionsLayout.bigCircleOffset = dp(36);
                }
                updatePopupTranslation();
            }
            if (bottomView != null && edgeGravity != Gravity.NO_GRAVITY) {
                bottomView.getLayoutParams().width = menuContainer.getMeasuredWidth() + dp(16);
            } else if (bottomView != null) {
                if (reactionsLayout.showCustomEmojiReaction()) {
                    bottomView.getLayoutParams().width = menuContainer.getMeasuredWidth() + dp(16);
                    updatePopupTranslation();
                } else {
                    bottomView.getLayoutParams().width = LayoutHelper.MATCH_PARENT;
                }
                if (popupWindowLayout.getSwipeBack() != null) {
                    ((LayoutParams) bottomView.getLayoutParams()).rightMargin = widthDiff + dp(36);
                } else {
                    ((LayoutParams) bottomView.getLayoutParams()).rightMargin = dp(36);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            if (edgeGravity != Gravity.NO_GRAVITY) {
                // the tail goes down past the free side of the menu
                final int padding = edgeGravity == Gravity.RIGHT ? reactionsLayout.getPaddingLeft() : reactionsLayout.getPaddingRight();
                reactionsLayout.bigCircleOffset = Math.max(reactionsLayout.getMeasuredWidth() - menuContainer.getMeasuredWidth() - dp(16), padding + dp(20));
            }
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            if (edgeGravity != Gravity.NO_GRAVITY && popupWindowLayout != null && bottomView != null) {
                bottomView.getLayoutParams().width = getMenuContainer().getMeasuredWidth() + dp(16);
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        }
        if (tooSmall) {
            setMeasuredDimension(getMeasuredWidthAndState() | MEASURED_STATE_TOO_SMALL, getMeasuredHeightAndState());
        }
        maxHeight = getMeasuredHeight();
    }

    private void updatePopupTranslation() {
        float x = (1f - progressToSwipeBack) * popupLayoutLeftOffset;
        popupWindowLayout.setTranslationX(x);
        if (bottomView != null) {
            bottomView.setTranslationX(x);
        }
    }

    public void applyViewBottom(FrameLayout bottomView) {
        this.bottomView = bottomView;
    }

    public void setReactionsLayout(ReactionsContainerLayout reactionsLayout) {
        this.reactionsLayout = reactionsLayout;
        if (reactionsLayout != null) {
            reactionsLayout.setChatScrimView(this);
        }
    }

    public void setPopupWindowLayout(ActionBarPopupWindow.ActionBarPopupWindowLayout popupWindowLayout) {
        this.popupWindowLayout = popupWindowLayout;
        popupWindowLayout.setOnSizeChangedListener(() -> {
            if (bottomView != null) {
                bottomViewYOffset = popupWindowLayout.getVisibleHeight() - popupWindowLayout.getMeasuredHeight();
                updateBottomViewPosition();
            }
        });
        if (popupWindowLayout.getSwipeBack() != null) {
            popupWindowLayout.getSwipeBack().addOnSwipeBackProgressListener((layout, toProgress, progress) -> {
                if (bottomView != null) {
                    bottomView.setAlpha(1f - progress);
                }
                progressToSwipeBack = progress;
                updatePopupTranslation();
            });
        }
    }

    private void updateBottomViewPosition() {
        if (bottomView != null) {
            bottomView.setTranslationY(Math.min(bottomViewYOffset, -hiddenSwipeBackHeight()) + expandSize + bottomViewReactionsOffset);
        }
    }

    private int hiddenSwipeBackHeight() {
        if (popupWindowLayout == null || popupWindowLayout.getSwipeBack() == null || popupWindowLayout.getSwipeBack().getChildCount() == 0) {
            return 0;
        }
        View main = popupWindowLayout.getSwipeBack().getChildAt(0);
        return Math.max(0, popupWindowLayout.getSwipeBack().getMeasuredHeight() - main.getMeasuredHeight());
    }

    public void setMaxHeight(int maxHeight) {
        this.maxHeight = maxHeight;
    }

    public void setExpandSize(float expandSize) {
        popupWindowLayout.setTranslationY(expandSize);
        this.expandSize = expandSize;
        updateBottomViewPosition();
    }

    public void setPopupAlpha(float alpha) {
        popupWindowLayout.setAlpha(alpha);
        if (bottomView != null) {
            bottomView.setAlpha(alpha);
        }
    }

    public void setReactionsTransitionProgress(float v) {
        popupWindowLayout.setReactionsTransitionProgress(v);
        if (bottomView != null) {
            bottomView.setAlpha(v);
            float scale = 0.5f + v * 0.5f;
            bottomView.setPivotX(bottomView.getMeasuredWidth());
            bottomView.setPivotY(0);
            bottomViewReactionsOffset = -popupWindowLayout.getMeasuredHeight() * (1f - v);
            updateBottomViewPosition();
            bottomView.setScaleX(scale);
            bottomView.setScaleY(scale);
        }
    }
}
