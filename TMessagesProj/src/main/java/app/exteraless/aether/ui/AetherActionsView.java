package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.Layout;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.aether.ui.AetherPageContent.Action;
import app.exteraless.services.ui.ServiceButtonsCell;

/** The buttons of a state and the note under them. */
final class AetherActionsView extends LinearLayout {

    private final Utilities.Callback<Action> onAction;
    private final TextView mainButton;
    private final TextView secondButton;
    private final TextView noteView;

    /** @param noteTop from the last button to the note, in dp */
    AetherActionsView(Context context, Theme.ResourcesProvider resourcesProvider, int noteTop, Utilities.Callback<Action> onAction) {
        super(context);
        this.onAction = onAction;
        setOrientation(VERTICAL);
        mainButton = ServiceButtonsCell.createMainButton(context, resourcesProvider);
        addView(mainButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, 24, 24, 24, 0));
        secondButton = ServiceButtonsCell.createCardButton(context, resourcesProvider);
        addView(secondButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, 24, ServiceButtonsCell.GAP, 24, 0));
        noteView = AetherNote.create(context, resourcesProvider);
        noteView.setGravity(Gravity.CENTER_HORIZONTAL);
        noteView.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        addView(noteView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 36, noteTop, 36, 0));
    }

    void bind(AetherPageContent content) {
        bindButton(mainButton, content.mainButton, content.mainAction);
        bindButton(secondButton, content.secondButton, content.secondAction);
        noteView.setText(content.note != 0 ? getString(content.note) : null);
        noteView.setVisibility(content.note != 0 ? VISIBLE : GONE);
    }

    private void bindButton(TextView button, int text, Action action) {
        button.setVisibility(text != 0 ? VISIBLE : GONE);
        button.setText(text != 0 ? getString(text) : null);
        button.setOnClickListener(text != 0 ? v -> onAction.run(action) : null);
    }
}
