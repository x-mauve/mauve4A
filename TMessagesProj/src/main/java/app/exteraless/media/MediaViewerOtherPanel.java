package app.exteraless.media;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;

/**
 * The Other side panel of the media viewer menu. Item views move between it and the main
 * list, so show and hide by id keep working: the popup searches both.
 */
public class MediaViewerOtherPanel {

    private final ArrayList<View> views = new ArrayList<>();
    private final ArrayList<MediaViewerMenu.Action> actions = new ArrayList<>();
    private LinearLayout items;
    private View row;
    private View tail;

    public void register(View view, MediaViewerMenu.Action action) {
        views.add(view);
        actions.add(action);
    }

    /**
     * Adds the Other row and its panel. Call after the last item is added.
     *
     * @param tail the first main list item that registered ones have to stay above
     */
    public void attach(Context context, ActionBarMenuItem menuItem, View tail) {
        this.tail = tail;

        ActionBarPopupWindow.ActionBarPopupWindowLayout layout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, 0, null);
        layout.setFitItems(true);

        ActionBarMenuSubItem back = ActionBarMenuItem.addItem(layout, R.drawable.msg_arrow_back, getString(R.string.Back), false, null);
        back.setOnClickListener(v -> menuItem.getPopupLayout().getSwipeBack().closeForeground());
        back.setColors(0xfffafafa, 0xfffafafa);
        back.setSelectorColor(0x0fffffff);

        FrameLayout gap = new FrameLayout(context);
        gap.setMinimumWidth(dp(196));
        gap.setBackgroundColor(0xff181818);
        layout.addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));

        items = new LinearLayout(context);
        items.setOrientation(LinearLayout.VERTICAL);
        layout.addView(items);

        ActionBarMenuSubItem other = menuItem.addSwipeBackItem(R.drawable.msg_list, null, getString(R.string.Other), layout);
        other.setColors(0xfffafafa, 0xfffafafa);
        // setColors leaves the arrow as it is, dark on the dark popup
        other.getRightIcon().setColorFilter(0xfffafafa);
        row = other;
        menuItem.setOverflowItems(items);
    }

    /** Sorts the items into the main list and the panel. Call right before the menu opens. */
    public void arrange() {
        boolean[] visible = new boolean[views.size()];
        boolean[] main = new boolean[views.size()];
        for (int i = 0; i < views.size(); i++) {
            visible[i] = views.get(i).getVisibility() == View.VISIBLE;
            main[i] = actions.get(i).config.Bool();
        }
        boolean[] overflow = MediaViewerMenu.overflow(visible, main);

        ViewGroup list = (ViewGroup) row.getParent();
        for (View view : views) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        boolean needRow = false;
        for (int i = 0; i < views.size(); i++) {
            View view = views.get(i);
            // the opening animation of the popup may have been cut off halfway
            view.setAlpha(view.isEnabled() ? 1f : 0.5f);
            view.setTranslationY(0);
            if (overflow[i]) {
                items.addView(view, view.getLayoutParams());
                needRow |= visible[i];
            } else {
                list.addView(view, list.indexOfChild(tail), view.getLayoutParams());
            }
        }
        row.setVisibility(needRow ? View.VISIBLE : View.GONE);
    }
}
