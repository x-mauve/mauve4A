package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.aether.ui.AetherPageContent.Action;

/** A state that needs the whole page: the logo, what happened and what to do about it. */
final class AetherStateView extends LinearLayout {

    private final AetherHeaderView headerView;
    private final AetherActionsView actionsView;

    AetherStateView(Context context, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Action> onAction) {
        super(context);
        setOrientation(VERTICAL);
        headerView = new AetherHeaderView(context, resourcesProvider);
        addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        actionsView = new AetherActionsView(context, resourcesProvider, 20, onAction);
        addView(actionsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    void bind(AetherPageContent content) {
        // Without buttons the logo stands nearer to the middle, and the ring around it needs room
        headerView.setDistances(content.loading ? 200 : 136, content.loading ? 32 : 18, 0);
        headerView.setTexts(getString(content.title), getString(content.text));
        headerView.setBadge(content.badge, content.redBadge);
        headerView.setLoading(content.loading);
        actionsView.bind(content);
    }
}
