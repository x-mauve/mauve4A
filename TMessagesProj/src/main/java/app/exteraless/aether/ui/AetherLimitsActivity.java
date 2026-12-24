package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.exteraless.aether.AetherConnector;
import app.exteraless.aether.AetherLimits;
import app.exteraless.aether.AetherOverview;
import app.exteraless.services.ui.ServiceButtonsCell;

/** Every limit of the plan, by how often it starts over. Shows the same numbers as the Aether page. */
public class AetherLimitsActivity extends AetherAccountScreen {

    private TextView dayNoteView;
    private TextView weekNoteView;
    private FrameLayout plansView;

    @Override
    public void onResume() {
        super.onResume();
        update();
        AetherConnector.loadOverview(currentAccount, this::update);
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEAetherAllLimits);
    }

    @Override
    protected void createViews(Context context) {
        dayNoteView = createNote(context, R.string.OEAetherLimitsDayNote);
        weekNoteView = createNote(context, R.string.OEAetherLimitsWeekNote);
        TextView button = ServiceButtonsCell.createMainButton(context, getResourceProvider());
        button.setText(getString(R.string.OEAetherOtherPlans));
        button.setOnClickListener(v -> openStore());
        plansView = new FrameLayout(context);
        plansView.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, Gravity.TOP, 24, 24, 24, 24));
    }

    private TextView createNote(Context context, int text) {
        TextView view = AetherNote.create(context, getResourceProvider());
        view.setPadding(dp(24), dp(10), dp(24), dp(12));
        view.setText(getString(text));
        return view;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        AetherOverview overview = AetherConnector.overview(currentAccount);
        if (overview == null) {
            return;
        }
        for (Map.Entry<AetherLimits.Section, List<AetherLimits.Row>> section : AetherLimits.sections(overview).entrySet()) {
            items.add(UItem.asHeader(AetherText.section(section.getKey())));
            for (AetherLimits.Row row : section.getValue()) {
                items.add(AetherLimitCell.Factory.of(AetherText.limit(row.key), row));
            }
            switch (section.getKey()) {
                case ARCHIVE:
                    items.add(UItem.asShadow(null));
                    break;
                case DAY:
                    items.add(UItem.asCustomShadow(dayNoteView, LayoutHelper.WRAP_CONTENT));
                    break;
                case WEEK:
                    items.add(UItem.asCustomShadow(weekNoteView, LayoutHelper.WRAP_CONTENT));
                    break;
            }
        }
        if (overview.links.store != null) {
            items.add(UItem.asCustomShadow(plansView, LayoutHelper.WRAP_CONTENT));
        }
    }

    private void openStore() {
        AetherOverview overview = AetherConnector.overview(currentAccount);
        if (overview != null) {
            AetherConnector.openLink(this, currentAccount, overview.links.store);
        }
    }
}
