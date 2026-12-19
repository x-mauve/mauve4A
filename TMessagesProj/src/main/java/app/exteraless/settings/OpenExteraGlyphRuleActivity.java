package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCheckbox2Cell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.SlideChooseView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import app.exteraless.glyph.GlyphAnimation;
import app.exteraless.glyph.GlyphBrightness;
import app.exteraless.glyph.GlyphConfig;
import app.exteraless.glyph.GlyphController;
import app.exteraless.glyph.GlyphDevice;
import app.exteraless.glyph.GlyphEvent;
import app.exteraless.glyph.GlyphRule;
import app.exteraless.glyph.GlyphRules;
import app.exteraless.glyph.GlyphSpeed;
import app.exteraless.glyph.GlyphZone;
import tw.nekomimi.nekogram.helpers.PopupHelper;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/** Editor of one glyph rule: the rule of an event type or the rule of a chat. */
public class OpenExteraGlyphRuleActivity extends BaseNekoSettingsActivity {

    private static final String ARG_EVENT = "event";
    private static final String ARG_DIALOG_ID = "dialog_id";

    private static final int TYPE_SLIDE = 100;
    // AltSeekbar fixes its title and range when created, so each fine slider has its own type.
    private static final int TYPE_SEEK_BRIGHTNESS = 101;
    private static final int TYPE_SEEK_MESSAGE_SPEED = 102;
    private static final int TYPE_SEEK_LASTING_SPEED = 103;
    private static final int TYPE_SEEK_LASTING_BRIGHTNESS = 104;

    /** Null when the screen edits a chat rule. */
    private GlyphEvent event;
    private long dialogId;

    private boolean ruleEnabled;
    /** Zones ticked on screen. A stored empty set shows up as all of them. */
    private final Set<String> checkedZones = new LinkedHashSet<>();
    private List<GlyphZone> zones;

    /** Animations picked on screen. Only the ones matching the rule type are shown and saved. */
    private GlyphAnimation messageAnimation;
    private GlyphAnimation lastingAnimation;
    /** Lasting animations offered for this rule; a chat rule's lasting section is for calls. */
    private List<GlyphAnimation> lastingAnimations;
    /** Brightness picked on screen; in a chat rule it is the message brightness. */
    private GlyphBrightness brightness;
    /** A chat rule's own call brightness, null while calls follow {@link #brightness}. */
    private GlyphBrightness lastingBrightness;
    /** Kept while another animation hides the row, so picking the timer restores it. */
    private boolean timerLoop;
    /** Read once: the main Glyph screen is the only place that flips it. */
    private boolean advanced;
    /** Speeds picked on screen. Kept exact even in basic mode, which only shows the nearest step. */
    private GlyphSpeed messageSpeed;
    private GlyphSpeed lastingSpeed;
    /** Runs of the message animation, 1..3; only advanced mode shows it. */
    private int repeats;

    private int enabledRow;
    private int zonesDividerRow;
    private int zonesHeaderRow;
    private int zonesStartRow;
    private int zonesEndRow;
    private int animationsDividerRow;
    private int messageAnimationHeaderRow;
    private int messageAnimationRow;
    private int messageSpeedHeaderRow;
    private int messageSpeedRow;
    private int repeatsHeaderRow;
    private int repeatsRow;
    private int messageBrightnessRow;
    private int lastingAnimationHeaderRow;
    private int lastingAnimationRow;
    private int lastingSpeedHeaderRow;
    private int lastingSpeedRow;
    private int lastingBrightnessRow;
    private int timerLoopRow;
    private int brightnessDividerRow;
    private int brightnessHeaderRow;
    private int brightnessRow;
    private int actionsDividerRow;
    private int previewRow;
    private int previewCallRow;
    private int deleteRow;
    private int infoRow;

    public static OpenExteraGlyphRuleActivity forEvent(GlyphEvent event) {
        Bundle args = new Bundle();
        args.putString(ARG_EVENT, event.name());
        return new OpenExteraGlyphRuleActivity(args);
    }

    public static OpenExteraGlyphRuleActivity forChat(long dialogId) {
        Bundle args = new Bundle();
        args.putLong(ARG_DIALOG_ID, dialogId);
        return new OpenExteraGlyphRuleActivity(args);
    }

    public OpenExteraGlyphRuleActivity(Bundle args) {
        super();
        arguments = args;
    }

    /** Chat title for a rule row, or the raw id when no account knows the chat. */
    static String chatName(int account, long dialogId) {
        String name = cachedChatName(account, dialogId);
        // Chat rules are shared by all accounts, so the chat may belong to another one.
        for (int a = 0; name.isEmpty() && a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (a != account && UserConfig.getInstance(a).isClientActivated()) {
                name = cachedChatName(a, dialogId);
            }
        }
        return name.isEmpty() ? String.valueOf(dialogId) : name;
    }

    private static String cachedChatName(int account, long dialogId) {
        MessagesController controller = MessagesController.getInstance(account);
        String name;
        if (DialogObject.isEncryptedDialog(dialogId)) {
            TLRPC.EncryptedChat chat = controller.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId));
            name = chat == null ? null : DialogObject.getName(controller.getUser(chat.user_id));
        } else {
            name = DialogObject.getName(controller.getUserOrChat(dialogId));
        }
        return name == null ? "" : name;
    }

    @Override
    public boolean onFragmentCreate() {
        GlyphConfig.init();
        String eventName = arguments == null ? null : arguments.getString(ARG_EVENT);
        dialogId = arguments == null ? 0 : arguments.getLong(ARG_DIALOG_ID, 0);
        GlyphRule rule;
        if (eventName != null) {
            try {
                event = GlyphEvent.valueOf(eventName);
            } catch (IllegalArgumentException e) {
                return false;
            }
            rule = GlyphRules.eventRule(event);
        } else if (dialogId != 0) {
            rule = GlyphRules.chatRule(dialogId);
            if (rule == null) {
                rule = GlyphRule.DEFAULT;
                GlyphRules.setChatRule(dialogId, rule);
            }
        } else {
            return false;
        }

        zones = GlyphDevice.current().zones;
        lastingAnimations = GlyphAnimation.lasting(event == null ? GlyphEvent.CALL : event);
        ruleEnabled = rule.enabled;
        messageAnimation = rule.messageAnimationOrDefault();
        lastingAnimation = rule.lastingAnimationOrDefault(
                event == null ? GlyphEvent.CALL : event);
        brightness = rule.brightnessOrDefault();
        lastingBrightness = rule.lastingBrightness;
        timerLoop = rule.timerLoop;
        advanced = GlyphConfig.advanced();
        messageSpeed = rule.messageSpeedOrDefault();
        lastingSpeed = rule.lastingSpeedOrDefault();
        repeats = rule.repeats;
        // Ids from another phone model can arrive with a settings backup.
        for (GlyphZone zone : zones) {
            if (rule.zones.contains(zone.id)) {
                checkedZones.add(zone.id);
            }
        }
        if (checkedZones.isEmpty()) {
            checkAllZones();
        }
        return super.onFragmentCreate();
    }

    @Override
    protected void updateRows() {
        super.updateRows();

        enabledRow = addRow();
        if (zones != null && !zones.isEmpty()) {
            zonesDividerRow = addRow();
            zonesHeaderRow = addRow();
            zonesStartRow = rowCount;
            rowCount += zones.size();
            zonesEndRow = rowCount;
        } else {
            zonesDividerRow = zonesHeaderRow = zonesStartRow = zonesEndRow = -1;
        }
        if (tunable() && !splitsBrightness()) {
            brightnessDividerRow = addRow();
            brightnessHeaderRow = advanced ? -1 : addRow();
            brightnessRow = addRow();
        } else {
            brightnessDividerRow = brightnessHeaderRow = brightnessRow = -1;
        }
        animationsDividerRow = addRow();
        if (showsMessageAnimation()) {
            messageAnimationHeaderRow = event == null ? addRow() : -1;
            messageAnimationRow = addRow();
            if (tunable()) {
                messageSpeedHeaderRow = advanced ? -1 : addRow();
                messageSpeedRow = addRow();
            } else {
                messageSpeedHeaderRow = messageSpeedRow = -1;
            }
            if (tunable() && advanced && messageAnimation.supportsRepeats()) {
                repeatsHeaderRow = addRow();
                repeatsRow = addRow();
            } else {
                repeatsHeaderRow = repeatsRow = -1;
            }
            messageBrightnessRow = splitsBrightness() ? addRow() : -1;
        } else {
            messageAnimationHeaderRow = messageAnimationRow = -1;
            messageSpeedHeaderRow = messageSpeedRow = -1;
            repeatsHeaderRow = repeatsRow = -1;
            messageBrightnessRow = -1;
        }
        if (showsLastingAnimation()) {
            lastingAnimationHeaderRow = event == null ? addRow() : -1;
            lastingAnimationRow = addRow();
            if (tunable() && lastingAnimation.supportsSpeed()) {
                lastingSpeedHeaderRow = advanced ? -1 : addRow();
                lastingSpeedRow = addRow();
            } else {
                lastingSpeedHeaderRow = lastingSpeedRow = -1;
            }
            lastingBrightnessRow = splitsBrightness() ? addRow() : -1;
        } else {
            lastingAnimationHeaderRow = lastingAnimationRow = -1;
            lastingSpeedHeaderRow = lastingSpeedRow = -1;
            lastingBrightnessRow = -1;
        }
        timerLoopRow = showsTimerLoop() ? addRow() : -1;
        actionsDividerRow = addRow();
        previewRow = addRow();
        previewCallRow = event == null ? addRow() : -1;
        deleteRow = event == null ? addRow() : -1;
        infoRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        if (event == null) {
            return chatName(currentAccount, dialogId);
        }
        switch (event) {
            case CALL:
                return getString(R.string.OEGlyphEventCall);
            case RECORDING:
                return getString(R.string.OEGlyphEventRecording);
            case MESSAGE:
            default:
                return getString(R.string.OEGlyphEventMessage);
        }
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == enabledRow) {
            ruleEnabled = !ruleEnabled;
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(ruleEnabled);
            }
            save();
        } else if (position >= zonesStartRow && position < zonesEndRow) {
            String id = zones.get(position - zonesStartRow).id;
            if (checkedZones.contains(id)) {
                if (checkedZones.size() == 1) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, getString(R.string.OEGlyphRuleLastZone))
                            .show();
                    return;
                }
                checkedZones.remove(id);
            } else {
                checkedZones.add(id);
            }
            if (view instanceof TextCheckbox2Cell) {
                ((TextCheckbox2Cell) view).setChecked(checkedZones.contains(id));
            }
            save();
        } else if (position == messageAnimationRow) {
            List<GlyphAnimation> options = GlyphAnimation.oneShot();
            showAnimationPicker(event == null
                            ? R.string.OEGlyphRuleMessageAnimation : R.string.OEGlyphRuleAnimation,
                    options, messageAnimation, index -> {
                        messageAnimation = options.get(index);
                        onAnimationPicked(GlyphEvent.MESSAGE);
                    });
        } else if (position == lastingAnimationRow) {
            showAnimationPicker(event == null
                            ? R.string.OEGlyphRuleCallAnimation : R.string.OEGlyphRuleAnimation,
                    lastingAnimations, lastingAnimation, index -> {
                        lastingAnimation = lastingAnimations.get(index);
                        onAnimationPicked(event != null ? event : GlyphEvent.CALL);
                    });
        } else if (position == timerLoopRow) {
            timerLoop = !timerLoop;
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(timerLoop);
            }
            save();
        } else if (position == previewRow) {
            // In a chat rule this row plays the message part; calls have their own row.
            GlyphController.getInstance().preview(event != null ? event : GlyphEvent.MESSAGE,
                    currentRule().effective(advanced));
        } else if (position == previewCallRow) {
            GlyphController.getInstance().preview(GlyphEvent.CALL, currentRule().effective(advanced));
        } else if (position == deleteRow) {
            GlyphRules.removeChatRule(dialogId);
            finishFragment();
        }
    }

    private void checkAllZones() {
        for (GlyphZone zone : zones) {
            checkedZones.add(zone.id);
        }
    }

    /** Chat rules cover messages and calls, event rules only their own event. */
    private boolean showsMessageAnimation() {
        return event == null || event == GlyphEvent.MESSAGE;
    }

    private boolean showsLastingAnimation() {
        return event != GlyphEvent.MESSAGE;
    }

    /** Only the recording rule can play the timer, and only while it is picked. */
    private boolean showsTimerLoop() {
        return event == GlyphEvent.RECORDING && lastingAnimation == GlyphAnimation.TIMER;
    }

    /** True when the rule has zones to pick; the Glyph Matrix has none. */
    private boolean hasZones() {
        return zones != null && !zones.isEmpty();
    }

    /** Brightness, speed and repeats work on glyph strips and on the Glyph Matrix. */
    private boolean tunable() {
        return hasZones() || GlyphDevice.current().kind == GlyphDevice.Kind.MATRIX;
    }

    /** Only advanced mode splits a chat rule's brightness into messages and calls. */
    private boolean splitsBrightness() {
        return event == null && advanced && tunable();
    }

    private GlyphBrightness shownLastingBrightness() {
        return lastingBrightness != null ? lastingBrightness : brightness;
    }

    /** The animations of one section in a dialog; the listener gets the index picked. */
    private void showAnimationPicker(int titleRes, List<GlyphAnimation> options,
                                     GlyphAnimation current, PopupHelper.OnItemClickListener onPick) {
        ArrayList<String> names = new ArrayList<>();
        for (GlyphAnimation animation : options) {
            names.add(getString(animationName(animation)));
        }
        PopupHelper.show(names, getString(titleRes), options.indexOf(current), getParentActivity(),
                onPick, resourcesProvider);
    }

    /**
     * Rows such as repeats and the timer loop come and go with the picked animation.
     * The list is folded away, so the pick plays once instead of sending the user to Preview.
     */
    private void onAnimationPicked(GlyphEvent played) {
        updateRows();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
        save();
        if (GlyphConfig.enabled()) {
            GlyphController.getInstance().preview(played, currentRule().effective(advanced));
        }
    }

    private static int animationName(GlyphAnimation animation) {
        switch (animation) {
            case BLINK:
                return R.string.OEGlyphAnimationBlink;
            case HEARTBEAT:
                return R.string.OEGlyphAnimationHeartbeat;
            case FADE:
                return R.string.OEGlyphAnimationFade;
            case BREATHE:
                return R.string.OEGlyphAnimationBreathe;
            case SOLID:
                return R.string.OEGlyphAnimationSolid;
            case WAVE:
                return R.string.OEGlyphAnimationWave;
            case CHASE:
                return R.string.OEGlyphAnimationChase;
            case PING_PONG:
                return R.string.OEGlyphAnimationPingPong;
            case SPARKLE:
                return R.string.OEGlyphAnimationSparkle;
            case FIREWORKS:
                return R.string.OEGlyphAnimationFireworks;
            case SNOWFALL:
                return R.string.OEGlyphAnimationSnowfall;
            case FILL:
                return R.string.OEGlyphAnimationFill;
            case COUNT:
                return R.string.OEGlyphAnimationCount;
            case VOICE:
                return R.string.OEGlyphAnimationVoice;
            case TIMER:
                return R.string.OEGlyphAnimationTimer;
            case PULSE:
            default:
                return R.string.OEGlyphAnimationPulse;
        }
    }

    /** Zones as they are stored: in layout order, with "all of them" as an empty set. */
    private Set<String> storedZones() {
        Set<String> stored = new LinkedHashSet<>();
        if (checkedZones.size() < zones.size()) {
            for (GlyphZone zone : zones) {
                if (checkedZones.contains(zone.id)) {
                    stored.add(zone.id);
                }
            }
        }
        return stored;
    }

    /** The rule as edited on screen. Only the sections this rule type shows are kept. */
    private GlyphRule currentRule() {
        boolean messages = showsMessageAnimation();
        boolean lasting = showsLastingAnimation();
        return new GlyphRule(ruleEnabled, storedZones(),
                messages ? messageAnimation : null, lasting ? lastingAnimation : null,
                brightness, timerLoop,
                messages ? messageSpeed : null, lasting ? lastingSpeed : null,
                messages ? repeats : 1, event == null ? lastingBrightness : null);
    }

    private void save() {
        GlyphRule rule = currentRule();
        if (event != null) {
            GlyphRules.setEventRule(event, rule);
        } else {
            GlyphRules.setChatRule(dialogId, rule);
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            GlyphSeekCell seek = null;
            if (viewType == TYPE_SEEK_BRIGHTNESS) {
                seek = new GlyphSeekCell(mContext, 1, 100, getString(R.string.OEGlyphRuleBrightness),
                        value -> formatString(R.string.OEGlyphBrightnessPercent, value),
                        new GlyphSeekCell.Listener() {
                            @Override
                            public void onChange(int value) {
                                brightness = GlyphBrightness.of(value);
                                save();
                            }

                            @Override
                            public void onRelease(int value) {
                                if (GlyphConfig.enabled()) {
                                    GlyphController.getInstance().flashBrightness(storedZones(), brightness);
                                }
                            }
                        });
            } else if (viewType == TYPE_SEEK_LASTING_BRIGHTNESS) {
                seek = new GlyphSeekCell(mContext, 1, 100, getString(R.string.OEGlyphRuleBrightness),
                        value -> formatString(R.string.OEGlyphBrightnessPercent, value),
                        new GlyphSeekCell.Listener() {
                            @Override
                            public void onChange(int value) {
                                lastingBrightness = GlyphBrightness.of(value);
                                save();
                            }

                            @Override
                            public void onRelease(int value) {
                                if (GlyphConfig.enabled()) {
                                    GlyphController.getInstance()
                                            .flashBrightness(storedZones(), shownLastingBrightness());
                                }
                            }
                        });
            } else if (viewType == TYPE_SEEK_MESSAGE_SPEED || viewType == TYPE_SEEK_LASTING_SPEED) {
                boolean forMessages = viewType == TYPE_SEEK_MESSAGE_SPEED;
                seek = new GlyphSeekCell(mContext, GlyphSpeed.MIN_TENTHS, GlyphSpeed.MAX_TENTHS,
                        getString(R.string.OEGlyphRuleSpeed), value -> GlyphSpeed.of(value).label(),
                        value -> {
                            if (forMessages) {
                                messageSpeed = GlyphSpeed.of(value);
                            } else {
                                lastingSpeed = GlyphSpeed.of(value);
                            }
                            save();
                        });
            }
            if (seek != null) {
                seek.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
                seek.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new org.telegram.ui.Components.RecyclerListView.Holder(seek);
            }
            if (viewType == TYPE_SLIDE) {
                SlideChooseView slide = new SlideChooseView(mContext, resourcesProvider);
                slide.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
                slide.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new org.telegram.ui.Components.RecyclerListView.Holder(slide);
            }
            return super.onCreateViewHolder(parent, viewType);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            if (position != -1 && (position == previewRow || position == previewCallRow)
                    && !GlyphConfig.enabled()) {
                return false;
            }
            return super.isEnabled(holder);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == zonesHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleGlyphs));
                    } else if (position == messageAnimationHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleMessages));
                    } else if (position == lastingAnimationHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleCalls));
                    } else if (position == brightnessHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleBrightness));
                    } else if (position == messageSpeedHeaderRow
                            || position == lastingSpeedHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleSpeed));
                    } else if (position == repeatsHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphRuleRepeats));
                    }
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == timerLoopRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphRuleTimerLoop),
                                timerLoop, false);
                    } else {
                        cell.setTextAndCheck(getString(R.string.OEGlyphRuleEnabled),
                                ruleEnabled, false);
                    }
                    break;
                }
                case TYPE_CHECKBOX: {
                    TextCheckbox2Cell cell = (TextCheckbox2Cell) holder.itemView;
                    GlyphZone zone = zones.get(position - zonesStartRow);
                    cell.setTextAndCheck(formatString(R.string.OEGlyphZone, zone.label),
                            checkedZones.contains(zone.id), position + 1 < zonesEndRow);
                    break;
                }
                case TYPE_SETTINGS: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    GlyphAnimation shown = position == messageAnimationRow
                            ? messageAnimation : lastingAnimation;
                    cell.setTextAndValue(getString(R.string.OEGlyphRuleAnimation),
                            getString(animationName(shown)), false);
                    break;
                }
                case TYPE_SLIDE: {
                    SlideChooseView slide = (SlideChooseView) holder.itemView;
                    if (position == brightnessRow) {
                        slide.setCallback(new SlideChooseView.Callback() {
                            @Override
                            public void onOptionSelected(int index) {
                                brightness = GlyphBrightness.of(GlyphBrightness.step(index));
                                // Basic mode shows one brightness, so the step replaces the call level too.
                                lastingBrightness = null;
                                save();
                            }

                            @Override
                            public void onTouchEnd() {
                                if (GlyphConfig.enabled()) {
                                    GlyphController.getInstance()
                                            .flashBrightness(storedZones(), brightness);
                                }
                            }
                        });
                        String[] labels = new String[GlyphBrightness.stepCount()];
                        for (int i = 0; i < labels.length; i++) {
                            labels[i] = formatString(R.string.OEGlyphBrightnessPercent,
                                    GlyphBrightness.step(i));
                        }
                        slide.setOptions(brightness.nearestStep(), labels);
                    } else if (position == messageSpeedRow || position == lastingSpeedRow) {
                        boolean forMessages = position == messageSpeedRow;
                        slide.setCallback(new SlideChooseView.Callback() {
                            @Override
                            public void onOptionSelected(int index) {
                                GlyphSpeed picked = GlyphSpeed.of(GlyphSpeed.step(index));
                                if (forMessages) {
                                    messageSpeed = picked;
                                } else {
                                    lastingSpeed = picked;
                                }
                                save();
                            }
                        });
                        GlyphSpeed shown = forMessages ? messageSpeed : lastingSpeed;
                        slide.setOptions(shown.nearestStep(), getString(R.string.OEGlyphSpeedSlow),
                                getString(R.string.OEGlyphSpeedNormal),
                                getString(R.string.OEGlyphSpeedFast));
                    } else if (position == repeatsRow) {
                        slide.setCallback(new SlideChooseView.Callback() {
                            @Override
                            public void onOptionSelected(int index) {
                                repeats = index + 1;
                                save();
                            }
                        });
                        slide.setOptions(repeats - 1, "1", "2", "3");
                    }
                    break;
                }
                case TYPE_SEEK_BRIGHTNESS:
                    ((GlyphSeekCell) holder.itemView).setProgress(brightness.percent);
                    break;
                case TYPE_SEEK_MESSAGE_SPEED:
                    ((GlyphSeekCell) holder.itemView).setProgress(messageSpeed.tenths);
                    break;
                case TYPE_SEEK_LASTING_SPEED:
                    ((GlyphSeekCell) holder.itemView).setProgress(lastingSpeed.tenths);
                    break;
                case TYPE_SEEK_LASTING_BRIGHTNESS:
                    ((GlyphSeekCell) holder.itemView).setProgress(shownLastingBrightness().percent);
                    break;
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == previewRow || position == previewCallRow) {
                        int text = event != null ? R.string.OEGlyphPreview
                                : position == previewRow ? R.string.OEGlyphPreviewMessage
                                : R.string.OEGlyphPreviewCall;
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon,
                                Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(text),
                                R.drawable.deproko_baseline_lamp_filled_24, position + 1 < infoRow);
                        cell.setEnabled(GlyphConfig.enabled(), false);
                    } else if (position == deleteRow) {
                        cell.setColors(Theme.key_text_RedRegular, Theme.key_text_RedRegular);
                        cell.setTextAndIcon(getString(R.string.OEGlyphRuleDelete),
                                R.drawable.msg_delete, false);
                        cell.setEnabled(true, false);
                    }
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(getString(event != null
                            ? R.string.OEGlyphRuleInfoEvent : R.string.OEGlyphRuleInfoChat));
                    cell.setBackground(Theme.getThemedDrawable(mContext,
                            R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == enabledRow || position == timerLoopRow) {
                return TYPE_CHECK;
            } else if (position == zonesHeaderRow || position == messageAnimationHeaderRow
                    || position == lastingAnimationHeaderRow || position == brightnessHeaderRow
                    || position == messageSpeedHeaderRow
                    || position == lastingSpeedHeaderRow || position == repeatsHeaderRow) {
                return TYPE_HEADER;
            } else if (position >= zonesStartRow && position < zonesEndRow) {
                return TYPE_CHECKBOX;
            } else if (position == messageAnimationRow || position == lastingAnimationRow) {
                return TYPE_SETTINGS;
            } else if (position == messageBrightnessRow) {
                return TYPE_SEEK_BRIGHTNESS;
            } else if (position == lastingBrightnessRow) {
                return TYPE_SEEK_LASTING_BRIGHTNESS;
            } else if (position == brightnessRow) {
                return advanced ? TYPE_SEEK_BRIGHTNESS : TYPE_SLIDE;
            } else if (position == messageSpeedRow) {
                return advanced ? TYPE_SEEK_MESSAGE_SPEED : TYPE_SLIDE;
            } else if (position == lastingSpeedRow) {
                return advanced ? TYPE_SEEK_LASTING_SPEED : TYPE_SLIDE;
            } else if (position == repeatsRow) {
                return TYPE_SLIDE;
            } else if (position == previewRow || position == previewCallRow
                    || position == deleteRow) {
                return TYPE_TEXT;
            } else if (position == infoRow) {
                return TYPE_INFO_PRIVACY;
            }
            return TYPE_SHADOW;
        }
    }
}
