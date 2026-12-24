package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.exteraless.aether.AetherConnector;
import app.exteraless.aether.AetherError;
import app.exteraless.aether.AetherFormat;
import app.exteraless.aether.AetherOverview;
import app.exteraless.aether.AetherSettings;
import app.exteraless.aether.AetherSettingsEditor;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceRowCell;
import tw.nekomimi.nekogram.helpers.PopupHelper;

/** The bot's settings. A control moves only after the server confirmed the change. */
public class AetherSettingsActivity extends AetherAccountScreen implements AetherSettingsEditor.Listener {

    private static final int ITEM_LANGUAGE = 1;
    private static final int ITEM_TTL = 2;
    private static final int ITEM_IN_CHAT = 3;
    private static final int ITEM_PREFIX = 4;
    private static final int ITEM_SECRET = 5;
    private static final int ITEM_LOADING = 10;
    /** Followed by the index of the mode. */
    private static final int ITEM_MODE = 100;

    private static final int LOADING_ROWS = 6;

    private AetherSettingsEditor editor;
    /** The first settings didn't come. */
    private boolean failed;
    private AetherChipsCell prefixView;
    private AetherSecretCell secretView;
    private TextView noteView;
    private View failedView;

    @Override
    public boolean onFragmentCreate() {
        editor = AetherConnector.settingsEditor(currentAccount, this);
        return super.onFragmentCreate();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The person may come back from the store with another plan
        editor.load();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEAetherSettings);
    }

    @Override
    protected void createViews(Context context) {
        prefixView = new AetherChipsCell(context, getResourceProvider(), prefix -> {
            // Going back to the old one matters only while another one is on its way
            if (editor.isChanging(AetherSettings.ACTIONS_PREFIX) || !prefix.equals(editor.settings().actionsPrefix.value)) {
                editor.change(AetherSettings.ACTIONS_PREFIX, prefix);
            }
        });
        secretView = new AetherSecretCell(context, getResourceProvider(), seconds -> editor.change(AetherSettings.VAULT_REVEAL_TTL_SECONDS, seconds));
        noteView = AetherNote.create(context, getResourceProvider());
        noteView.setPadding(dp(24), dp(10), dp(24), dp(12));
        noteView.setText(getString(R.string.OEAetherConfirmNote));
        failedView = createFailedView(context);
        bindViews();
    }

    private View createFailedView(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER);
        TextView text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        text.setGravity(Gravity.CENTER);
        text.setText(getString(R.string.OEAetherNoAnswer));
        ThemeBind.textColor(text, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        view.addView(text, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 0));
        TextView button = ServiceButtonsCell.createCardButton(context, getResourceProvider());
        button.setText(getString(R.string.OEAetherTryAgain));
        button.setOnClickListener(v -> {
            failed = false;
            editor.load();
            update();
        });
        view.addView(button, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, ServiceButtonsCell.HEIGHT, 24, 16, 24, 0));
        return view;
    }

    @Override
    public void onChanged() {
        failed = false;
        bindViews();
        update();
    }

    @Override
    public void onError(AetherError error) {
        if (editor.settings() == null) {
            failed = true;
            update();
        } else if (isConnected() && error.kind == AetherError.Kind.PLAN_REQUIRED && error.tier != null) {
            showPlan(error.tier);
        } else if (isConnected() && BulletinFactory.canShowBulletin(this)) {
            BulletinFactory.of(this).createErrorBulletin(getString(R.string.OEAetherChangeFailed)).show();
        }
    }

    private void bindViews() {
        AetherSettings settings = editor.settings();
        if (settings == null || prefixView == null) {
            return;
        }
        prefixView.bind(choices(settings.actionsPrefix), settings.actionsPrefix.value, editor.isChanging(AetherSettings.ACTIONS_PREFIX));
        List<Long> stops = stops(settings);
        if (stops.size() > 1) {
            secretView.bind(stops, settings.vaultRevealTtlSeconds.value, editor.isChanging(AetherSettings.VAULT_REVEAL_TTL_SECONDS));
        }
    }

    /** What can be chosen, the current value always among it. */
    private static <T> List<T> choices(AetherSettings.Setting<T> setting) {
        List<T> choices = new ArrayList<>(setting.options);
        if (!choices.contains(setting.value)) {
            choices.add(setting.value);
        }
        return choices;
    }

    private static List<Long> stops(AetherSettings settings) {
        List<Long> stops = choices(settings.vaultRevealTtlSeconds);
        Collections.sort(stops);
        return stops;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        AetherSettings settings = editor.settings();
        if (settings == null && failed) {
            UItem item = UItem.asFullscreenCustom(failedView, 0, true);
            // On the background of the screen, not in a section
            item.transparent = true;
            items.add(item);
            return;
        }
        if (settings == null) {
            for (int i = 0; i < LOADING_ROWS; i++) {
                items.add(UItem.asFlicker(ITEM_LOADING + i, FlickerLoadingView.USERS2_TYPE));
            }
            return;
        }

        items.add(UItem.asHeader(getString(R.string.OEAetherLanguage)));
        items.add(row(ITEM_LANGUAGE, R.string.OEAetherLanguage, getString(R.string.OEAetherLanguageInfo),
                AetherText.language(settings.language.value), settings.language, AetherSettings.LANGUAGE));

        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEAetherFull)));
        addModes(items, settings.retentionMode);

        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEAetherAutoDelete)));
        items.add(row(ITEM_TTL, R.string.OEAetherTtl, null, ttl(settings.retentionTtlSeconds.value),
                settings.retentionTtlSeconds, AetherSettings.RETENTION_TTL_SECONDS));
        if (settings.retentionInChat.lockedTier != null) {
            items.add(row(ITEM_IN_CHAT, R.string.OEAetherInChat, getString(R.string.OEAetherInChatInfo), null,
                    settings.retentionInChat, AetherSettings.RETENTION_IN_CHAT));
        } else {
            items.add(waiting(AetherSettings.RETENTION_IN_CHAT, ServiceRowCell.Factory.asSwitch(ITEM_IN_CHAT, 0,
                    getString(R.string.OEAetherInChat), getString(R.string.OEAetherInChatInfo), settings.retentionInChat.value)));
        }

        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.OEAetherLimitActions)));
        if (settings.actionsPrefix.lockedTier != null) {
            items.add(row(ITEM_PREFIX, R.string.OEAetherPrefix, getString(R.string.OEAetherPrefixInfo), null,
                    settings.actionsPrefix, AetherSettings.ACTIONS_PREFIX));
        } else {
            items.add(UItem.asCustom(prefixView, LayoutHelper.WRAP_CONTENT));
        }

        items.add(UItem.asShadow(null));
        // The name of a part of Aether, like Actions
        items.add(UItem.asHeader("Vault"));
        String secret = AetherText.duration(settings.vaultRevealTtlSeconds.value);
        String tier = settings.vaultRevealTtlSeconds.lockedTier;
        if (tier != null) {
            // Without the time: the server names the saved one, and a smaller plan goes by another
            items.add(row(ITEM_SECRET, R.string.OEAetherSecret, tier.isEmpty() ? null
                    : formatString(R.string.OEAetherSecretLocked, AetherFormat.planName(tier)),
                    null, settings.vaultRevealTtlSeconds, AetherSettings.VAULT_REVEAL_TTL_SECONDS));
        } else if (stops(settings).size() > 1) {
            items.add(UItem.asCustom(secretView, LayoutHelper.WRAP_CONTENT));
        } else {
            items.add(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asValue(ITEM_SECRET, 0, getString(R.string.OEAetherSecret), null, secret)));
        }
        items.add(UItem.asCustomShadow(noteView, LayoutHelper.WRAP_CONTENT));
    }

    private void addModes(ArrayList<UItem> items, AetherSettings.Setting<String> setting) {
        List<String> modes = choices(setting);
        for (int i = 0; i < modes.size(); i++) {
            String mode = modes.get(i);
            CharSequence title = mode;
            CharSequence info = null;
            if ("keep".equals(mode)) {
                title = getString(R.string.OEAetherKeep);
                info = getString(R.string.OEAetherKeepInfo);
            } else if ("rotate".equals(mode)) {
                title = getString(R.string.OEAetherRotate);
                info = getString(R.string.OEAetherRotateInfo);
            }
            boolean chosen = mode.equals(setting.value);
            // The chosen one keeps its mark, or nobody could tell which one it is
            UItem item = setting.lockedTier != null && !chosen
                    ? ServiceRowCell.Factory.asLocked(ITEM_MODE + i, title, info, AetherFormat.planName(setting.lockedTier),
                    AetherPlanBulletin.availableFrom(setting.lockedTier))
                    : waiting(AetherSettings.RETENTION_MODE, ServiceRowCell.Factory.asRadio(ITEM_MODE + i, title, info, chosen));
            items.add(ServiceRowCell.Factory.roomy(item));
        }
    }

    /** A row with its value, or with a lock when the plan doesn't include it. */
    private UItem row(int id, int title, CharSequence info, CharSequence value, AetherSettings.Setting<?> setting, String field) {
        return ServiceRowCell.Factory.roomy(setting.lockedTier != null
                ? ServiceRowCell.Factory.asLocked(id, getString(title), info, AetherFormat.planName(setting.lockedTier),
                    AetherPlanBulletin.availableFrom(setting.lockedTier))
                : waiting(field, ServiceRowCell.Factory.asLink(id, 0, getString(title), info, value)));
    }

    private UItem waiting(String field, UItem item) {
        return ServiceRowCell.Factory.roomy(editor.isChanging(field) ? ServiceRowCell.Factory.waiting(item) : item);
    }

    private static String ttl(long seconds) {
        return seconds == 0 ? getString(R.string.OEAetherNever) : AetherText.duration(seconds);
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        AetherSettings settings = editor.settings();
        if (settings == null) {
            return;
        }
        if (item.id == ITEM_LANGUAGE) {
            choose(R.string.OEAetherLanguage, settings.language, AetherSettings.LANGUAGE, AetherText::language);
        } else if (item.id == ITEM_TTL) {
            choose(R.string.OEAetherTtl, settings.retentionTtlSeconds, AetherSettings.RETENTION_TTL_SECONDS, AetherSettingsActivity::ttl);
        } else if (item.id == ITEM_IN_CHAT) {
            change(settings.retentionInChat, AetherSettings.RETENTION_IN_CHAT, !settings.retentionInChat.value);
        } else if (item.id == ITEM_PREFIX) {
            showPlan(settings.actionsPrefix.lockedTier);
        } else if (item.id == ITEM_SECRET) {
            showPlan(settings.vaultRevealTtlSeconds.lockedTier);
        } else if (item.id >= ITEM_MODE) {
            List<String> modes = choices(settings.retentionMode);
            if (item.id - ITEM_MODE < modes.size()) {
                change(settings.retentionMode, AetherSettings.RETENTION_MODE, modes.get(item.id - ITEM_MODE));
            }
        }
    }

    private <T> void choose(int title, AetherSettings.Setting<T> setting, String field, Utilities.CallbackReturn<T, String> name) {
        if (setting.lockedTier != null) {
            showPlan(setting.lockedTier);
            return;
        }
        if (getParentActivity() == null) {
            return;
        }
        List<T> choices = choices(setting);
        ArrayList<String> names = new ArrayList<>();
        for (T choice : choices) {
            names.add(name.run(choice));
        }
        PopupHelper.show(names, getString(title), choices.indexOf(setting.value), getParentActivity(),
                index -> change(setting, field, choices.get(index)), getResourceProvider());
    }

    private <T> void change(AetherSettings.Setting<T> setting, String field, T value) {
        if (value.equals(setting.value) || editor.isChanging(field)) {
            return;
        }
        if (setting.lockedTier != null) {
            showPlan(setting.lockedTier);
        } else {
            editor.change(field, value);
        }
    }

    private void showPlan(String tier) {
        if (tier == null) {
            return;
        }
        AetherOverview overview = AetherConnector.overview(currentAccount);
        AetherPlanBulletin.show(this, AetherPlanBulletin.availableFrom(tier), overview != null ? overview.links.store : null);
    }
}
