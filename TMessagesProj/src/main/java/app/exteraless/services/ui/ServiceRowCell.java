package app.exteraless.services.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.RadioButton;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import app.exteraless.appearance.M3CircularProgress;

/** A title with a switch, a radio button, a small button, a lock or a short value at the end. The icon, or an avatar in its place, and the subtitle, which wraps, are optional. */
public final class ServiceRowCell extends FrameLayout {

    private static final int TEXT_LEFT = 71;
    /** In line with the plain rows of the app. */
    public static final int TEXT_LEFT_ROOMY = 60;
    private static final int TEXT_LEFT_NO_ICON = 21;
    private static final int AVATAR = 44;
    private static final int TEXT_LEFT_AVATAR = 21 + AVATAR + 18;
    /** Width of the part at the end that belongs to the switch when the rest of the row opens something. */
    private static final int SWITCH_AREA = 72;
    private static final int BUTTON_HEIGHT = 44;
    private static final int SPINNER = 24;
    private static final float SPINNER_STROKE = 2.5f;
    private static final int RADIO = 22;
    private static final int LOCK = 18;
    private static final float FADED = 0.5f;

    private final Theme.ResourcesProvider resourcesProvider;
    private final ImageView iconView;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView valueView;
    private final Switch switchView;
    private final RadioButton radioView;
    private final TextView buttonView;
    private final LinearLayout row;
    /** Drawn in place of the button. */
    private RadialProgressView spinner;
    /** Null until a row needs it. */
    private BackupImageView avatarView;
    private int textLeft;
    private boolean hasSwitch;
    private boolean hasRadio;
    /** What a screen reader says of the value, which may have an icon in it. */
    private CharSequence value;
    private boolean opens;
    private boolean divider;
    private int titleColorKey = Theme.key_windowBackgroundWhiteBlackText;
    private int iconColorKey = Theme.key_windowBackgroundWhiteGrayIcon;
    private int buttonColorKey = -1;
    private int valueColorKey = Theme.key_windowBackgroundWhiteValueText;
    private int subtitleColorKey = Theme.key_windowBackgroundWhiteGrayText2;
    private int itemId;

    public ServiceRowCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        // The thumb of the switch sticks out of its bounds
        setClipChildren(false);
        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.colorFilter(iconView, iconColorKey, resourcesProvider, PorterDuff.Mode.SRC_IN);
        addView(iconView, LayoutHelper.createFrame(24, 24, side | Gravity.CENTER_VERTICAL, 21, 0, 21, 0));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setGravity(side);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        ThemeBind.textColor(titleView, titleColorKey, resourcesProvider);
        texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setGravity(side);
        ThemeBind.textColor(subtitleView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

        valueView = new TextView(context);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        valueView.setSingleLine(true);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        ThemeBind.textColor(valueView, valueColorKey, resourcesProvider);

        switchView = new Switch(context, resourcesProvider);
        switchView.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        switchView.setFocusable(false);

        radioView = new RadioButton(context);
        radioView.setSize(dp(RADIO - 2));
        ThemeBind.radioColors(radioView, Theme.key_radioBackground, Theme.key_featuredStickers_addButton, resourcesProvider);

        // The list handles the tap, see isOnButton
        buttonView = new TextView(context);
        buttonView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        buttonView.setTypeface(AndroidUtilities.bold());
        buttonView.setGravity(Gravity.CENTER);
        buttonView.setSingleLine(true);
        buttonView.setEllipsize(TextUtils.TruncateAt.END);
        buttonView.setPadding(dp(16), 0, dp(16), 0);

        row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        LinearLayout.LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams valueParams = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, rtl ? 0 : 12, 0, rtl ? 12 : 0, 0);
        LinearLayout.LayoutParams switchParams = LayoutHelper.createLinear(37, 40, rtl ? 0 : 14, 0, rtl ? 14 : 0, 0);
        LinearLayout.LayoutParams radioParams = LayoutHelper.createLinear(RADIO, RADIO, rtl ? 0 : 18, 0, rtl ? 18 : 0, 0);
        LinearLayout.LayoutParams buttonParams = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, BUTTON_HEIGHT, rtl ? 0 : 12, 0, rtl ? 12 : 0, 0);
        if (rtl) {
            row.addView(buttonView, buttonParams);
            row.addView(switchView, switchParams);
            row.addView(radioView, radioParams);
            row.addView(valueView, valueParams);
            row.addView(texts, textsParams);
        } else {
            row.addView(texts, textsParams);
            row.addView(valueView, valueParams);
            row.addView(radioView, radioParams);
            row.addView(switchView, switchParams);
            row.addView(buttonView, buttonParams);
        }
        addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL,
                rtl ? 21 : TEXT_LEFT, 11, rtl ? TEXT_LEFT : 21, 11));
    }

    public void bind(UItem item, boolean divider) {
        // A switch that moves under the finger slides, one that comes with another row doesn't
        boolean animated = itemId == item.id;
        itemId = item.id;
        boolean danger = item.object == Kind.DANGER;
        // Gray instead of half transparent, so the text stays readable
        boolean muted = item.object == Kind.OFF || item.object == Kind.LINK && !item.enabled && !item.collapsed;
        setColors(danger ? Theme.key_text_RedRegular : muted ? Theme.key_windowBackgroundWhiteGrayText2 : Theme.key_windowBackgroundWhiteBlackText,
                danger ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayIcon);
        opens = item.object == Kind.SWITCH_AND_LINK;
        hasSwitch = item.object == Kind.SWITCH || opens;
        this.divider = divider;
        iconView.setImageResource(item.iconResId);
        boolean hasAvatar = item.object2 instanceof Person;
        setAvatar(hasAvatar ? (Person) item.object2 : null);
        setTextLeft(hasAvatar ? TEXT_LEFT_AVATAR : item.iconResId == 0 ? TEXT_LEFT_NO_ICON : item.include ? TEXT_LEFT_ROOMY : TEXT_LEFT);
        titleView.setText(item.text);
        // Names can be long, and everywhere else in the app they take one line
        titleView.setMaxLines(hasAvatar ? 1 : Integer.MAX_VALUE);
        subtitleView.setText(item.subtext);
        subtitleView.setVisibility(TextUtils.isEmpty(item.subtext) ? GONE : VISIBLE);
        boolean subtitle = !TextUtils.isEmpty(item.subtext);
        setMinimumHeight(dp(item.include ? subtitle ? 68 : 56 : subtitle ? 64 : 50));
        boolean hasButton = item.object == Kind.BUTTON;
        boolean locked = item.object == Kind.LOCKED;
        value = locked ? (CharSequence) item.object2 : item.textValue;
        valueView.setText(hasButton ? null : locked ? withLock(item.textValue) : value);
        boolean event = item.object == Kind.EVENT;
        setValueColor(locked || event ? Theme.key_windowBackgroundWhiteGrayText2 : Theme.key_windowBackgroundWhiteValueText);
        setSubtitleColor(event && item.red ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayText2);
        valueView.setVisibility(hasButton || !locked && TextUtils.isEmpty(item.textValue) ? GONE : VISIBLE);
        buttonView.setText(hasButton ? item.textValue : null);
        boolean loading = hasButton && item.locked;
        // Keeps its width, so the texts don't move
        buttonView.setVisibility(loading ? INVISIBLE : hasButton ? VISIBLE : GONE);
        if (hasButton) {
            setButtonColors(item.red);
        }
        setLoading(loading, item.red);
        switchView.setVisibility(hasSwitch ? VISIBLE : GONE);
        switchView.setChecked(item.checked, animated);
        hasRadio = item.object == Kind.RADIO;
        radioView.setVisibility(hasRadio ? VISIBLE : GONE);
        radioView.setChecked(item.checked, animated);
        for (View control : new View[]{valueView, switchView, radioView, buttonView}) {
            control.setAlpha(item.collapsed ? FADED : 1f);
        }
        // Room for the line that separates the switch
        titleView.setPadding(LocaleController.isRTL && opens ? dp(14) : 0, 0, LocaleController.isRTL || !opens ? 0 : dp(14), 0);
        subtitleView.setPadding(titleView.getPaddingLeft(), 0, titleView.getPaddingRight(), 0);
        invalidate();
    }

    /** Whether a tap at this point is meant for the switch and not for the row. */
    public boolean isOnSwitch(float x) {
        // Zero comes from a screen reader, which taps the row as a whole
        return LocaleController.isRTL ? x > 0 && x < dp(SWITCH_AREA) : x > getWidth() - dp(SWITCH_AREA);
    }

    /** Whether a tap at this point is meant for the button. */
    public boolean isOnButton(float x) {
        if (buttonView.getVisibility() != VISIBLE) {
            return false;
        }
        // Zero comes from a screen reader, which reads the button as a part of the row
        return x == 0 || x >= row.getLeft() + buttonView.getLeft() && x <= row.getLeft() + buttonView.getRight();
    }

    /** @param person null for a row without an avatar */
    private void setAvatar(Person person) {
        if (person == null) {
            if (avatarView != null) {
                avatarView.setImageDrawable(null);
                avatarView.setVisibility(GONE);
            }
            return;
        }
        if (avatarView == null) {
            avatarView = new BackupImageView(getContext());
            avatarView.setRoundRadius(dp(AVATAR / 2f));
            addView(avatarView, LayoutHelper.createFrame(AVATAR, AVATAR,
                    (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL, 21, 0, 21, 0));
        }
        avatarView.setVisibility(VISIBLE);
        TLRPC.User user = person.user;
        if (user == null) {
            // Looks like a deleted account then
            user = new TLRPC.TL_userEmpty();
            user.id = person.id;
        }
        AvatarDrawable placeholder = new AvatarDrawable();
        placeholder.setInfo(user);
        avatarView.setForUserOrChat(user, placeholder);
    }

    private void setLoading(boolean loading, boolean red) {
        if (!loading) {
            spinner = null;
        } else if (spinner == null) {
            spinner = new RadialProgressView(getContext(), resourcesProvider);
            spinner.setProgressColorKey(red ? Theme.key_text_RedRegular : Theme.key_featuredStickers_addButton);
            spinner.setStyle(M3CircularProgress.STYLE_CIRCULAR);
            spinner.setStrokeWidth(SPINNER_STROKE);
            spinner.setSize(dp(SPINNER - SPINNER_STROKE));
        }
    }

    private void setColors(int titleKey, int iconKey) {
        if (titleColorKey != titleKey) {
            titleColorKey = titleKey;
            ThemeBind.textColor(titleView, titleKey, resourcesProvider);
        }
        if (iconColorKey != iconKey) {
            iconColorKey = iconKey;
            ThemeBind.colorFilter(iconView, iconKey, resourcesProvider, PorterDuff.Mode.SRC_IN);
        }
    }

    private void setSubtitleColor(int colorKey) {
        if (subtitleColorKey != colorKey) {
            subtitleColorKey = colorKey;
            ThemeBind.textColor(subtitleView, colorKey, resourcesProvider);
        }
    }

    private void setValueColor(int colorKey) {
        if (valueColorKey != colorKey) {
            valueColorKey = colorKey;
            ThemeBind.textColor(valueView, colorKey, resourcesProvider);
        }
    }

    private static CharSequence withLock(CharSequence text) {
        SpannableStringBuilder label = new SpannableStringBuilder("l ").append(text);
        ColoredImageSpan span = new ColoredImageSpan(R.drawable.aether_lock_24, ColoredImageSpan.ALIGN_CENTER);
        span.setSize(dp(LOCK));
        label.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return label;
    }

    private void setButtonColors(boolean red) {
        int color = red ? Theme.key_text_RedRegular : Theme.key_featuredStickers_addButton;
        if (buttonColorKey == color) {
            return;
        }
        buttonColorKey = color;
        ThemeBind.textColor(buttonView, color, resourcesProvider);
        Drawable background = Theme.createRoundRectDrawable(dp(ExteraConfig.getPillRadius(BUTTON_HEIGHT / 2f)), 0xFFFFFFFF);
        ThemeBind.drawableColorFilter(buttonView, background, ThemeBind.blend(Theme.key_windowBackgroundWhite, color, red ? 0.1f : 0.12f),
                resourcesProvider, PorterDuff.Mode.SRC_IN);
        buttonView.setBackground(background);
    }

    private void setTextLeft(int left) {
        if (textLeft == left) {
            return;
        }
        textLeft = left;
        LayoutParams params = (LayoutParams) row.getLayoutParams();
        if (LocaleController.isRTL) {
            params.rightMargin = dp(left);
        } else {
            params.leftMargin = dp(left);
        }
        row.setLayoutParams(params);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        valueView.setMaxWidth(width / 2);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (opens) {
            int x = LocaleController.isRTL ? dp(SWITCH_AREA) : getMeasuredWidth() - dp(SWITCH_AREA) - 1;
            int middle = getMeasuredHeight() / 2;
            canvas.drawLine(x, middle - dp(11), x, middle + dp(11), Theme.dividerPaint);
        }
        if (spinner != null) {
            spinner.draw(canvas, row.getLeft() + (buttonView.getLeft() + buttonView.getRight()) / 2f, getHeight() / 2f);
            invalidate();
        }
        if (divider) {
            int y = getMeasuredHeight() - 1;
            boolean rtl = LocaleController.isRTL;
            canvas.drawLine(rtl ? 0 : dp(textLeft), y, getMeasuredWidth() - (rtl ? dp(textLeft) : 0), y, Theme.dividerPaint);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        StringBuilder text = new StringBuilder(titleView.getText());
        if (subtitleView.getVisibility() == VISIBLE) {
            text.append('\n').append(subtitleView.getText());
        }
        if (valueView.getVisibility() == VISIBLE) {
            text.append('\n').append(value);
        }
        if (buttonView.getVisibility() == VISIBLE) {
            text.append('\n').append(buttonView.getText());
            info.setClassName("android.widget.Button");
        }
        info.setContentDescription(text);
        if (hasSwitch) {
            // A screen reader opens the screen, which has the same switch
            info.setClassName(opens ? "android.widget.Button" : "android.widget.Switch");
            info.setCheckable(true);
            info.setChecked(switchView.isChecked());
        } else if (hasRadio) {
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(radioView.isChecked());
        }
    }

    private enum Kind {
        SWITCH,
        SWITCH_AND_LINK,
        RADIO,
        LOCKED,
        VALUE,
        LINK,
        BUTTON,
        DANGER,
        OFF,
        EVENT
    }

    /** Whose avatar stands in place of the icon. */
    private static final class Person {
        final long id;
        final TLRPC.User user;

        Person(long id, TLRPC.User user) {
            this.id = id;
            this.user = user;
        }
    }

    public static final class Factory extends UItem.UItemFactory<ServiceRowCell> {

        static {
            setup(new Factory());
        }

        /** A row that toggles something when it is tapped. */
        public static UItem asSwitch(int id, int icon, CharSequence title, CharSequence subtitle, boolean checked) {
            UItem item = create(id, icon, title, subtitle, Kind.SWITCH);
            item.checked = checked;
            return item;
        }

        /** A row that opens something, with a switch that is tapped separately, see {@link #isOnSwitch}. */
        public static UItem asSwitchAndLink(int id, int icon, CharSequence title, CharSequence subtitle, boolean checked) {
            UItem item = create(id, icon, title, subtitle, Kind.SWITCH_AND_LINK);
            item.checked = checked;
            return item;
        }

        /** One of a few rows of which one is chosen. */
        public static UItem asRadio(int id, CharSequence title, CharSequence subtitle, boolean checked) {
            UItem item = create(id, 0, title, subtitle, Kind.RADIO);
            item.checked = checked;
            return item;
        }

        /**
         * A row with a lock in place of its control.
         *
         * @param reason      stands next to the lock
         * @param description what a screen reader says instead of both
         */
        public static UItem asLocked(int id, CharSequence title, CharSequence subtitle, CharSequence reason, CharSequence description) {
            UItem item = create(id, 0, title, subtitle, Kind.LOCKED);
            item.textValue = reason;
            item.object2 = description;
            return item;
        }

        /** The control waits for something and can't be used meanwhile. */
        public static UItem waiting(UItem item) {
            item.collapsed = true;
            item.enabled = false;
            return item;
        }

        /** A row that opens something when it is tapped. */
        public static UItem asLink(int id, int icon, CharSequence title, CharSequence subtitle, CharSequence value) {
            UItem item = create(id, icon, title, subtitle, Kind.LINK);
            item.textValue = value;
            return item;
        }

        /** A row that only shows a value. */
        public static UItem asValue(int id, int icon, CharSequence title, CharSequence subtitle, CharSequence value) {
            UItem item = create(id, icon, title, subtitle, Kind.VALUE);
            item.textValue = value;
            item.enabled = false;
            return item;
        }

        /** Something that happened, with its time at the end. */
        public static UItem asEvent(int id, CharSequence title, CharSequence subtitle, CharSequence time, boolean red) {
            UItem item = create(id, 0, title, subtitle, Kind.EVENT);
            item.textValue = time;
            item.red = red;
            item.enabled = false;
            return roomy(item);
        }

        /** A row with a small button, which is tapped separately, see {@link #isOnButton}. */
        public static UItem asButton(int id, int icon, CharSequence title, CharSequence subtitle, CharSequence button, boolean red) {
            UItem item = create(id, icon, title, subtitle, Kind.BUTTON);
            item.textValue = button;
            item.red = red;
            return roomy(item);
        }

        /** The button is at work: a spinner stands in its place. */
        public static UItem loading(UItem item) {
            item.locked = true;
            return item;
        }

        /** A red row for something that takes a thing away. */
        public static UItem asDanger(int id, int icon, CharSequence title, CharSequence subtitle) {
            return roomy(create(id, icon, title, subtitle, Kind.DANGER));
        }

        /** A gray row for something that doesn't work right now. */
        public static UItem asOff(int id, int icon, CharSequence title) {
            UItem item = create(id, icon, title, null, Kind.OFF);
            item.enabled = false;
            return item;
        }

        /** Makes the row a little higher, with the text nearer to the icon, as the design of Aether has them. */
        public static UItem roomy(UItem item) {
            item.include = true;
            return item;
        }

        /**
         * A row about a person, with the avatar in place of the icon.
         *
         * @param user null when nothing is known about them
         */
        public static UItem withAvatar(UItem item, long userId, TLRPC.User user) {
            item.object2 = new Person(userId, user);
            return item;
        }

        /** Whom the row is about, 0 for nobody. */
        public static long userId(UItem item) {
            return item.object2 instanceof Person ? ((Person) item.object2).id : 0;
        }

        private static UItem create(int id, int icon, CharSequence title, CharSequence subtitle, Kind kind) {
            UItem item = UItem.ofFactory(Factory.class);
            item.id = id;
            item.iconResId = icon;
            item.text = title;
            item.subtext = subtitle;
            item.object = kind;
            return item;
        }

        @Override
        public ServiceRowCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new ServiceRowCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((ServiceRowCell) view).bind(item, divider);
        }

        private static TLRPC.User user(UItem item) {
            return item.object2 instanceof Person ? ((Person) item.object2).user : null;
        }

        // The row stays the same one when its texts change
        @Override
        public boolean equals(UItem a, UItem b) {
            return a.id == b.id && userId(a) == userId(b);
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.checked == b.checked && a.enabled == b.enabled && a.object == b.object && a.red == b.red && a.locked == b.locked && a.include == b.include && a.collapsed == b.collapsed && a.iconResId == b.iconResId && TextUtils.equals(a.text, b.text)
                    && user(a) == user(b) && TextUtils.equals(a.subtext, b.subtext) && TextUtils.equals(a.textValue, b.textValue);
        }
    }
}
