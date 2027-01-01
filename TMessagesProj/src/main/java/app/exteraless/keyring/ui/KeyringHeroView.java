package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedColor;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.keyring.KeyringSnapshot;

/** The top card of the Keyring page: whose account it is, the state of its phrase, and keys on a ring. */
final class KeyringHeroView extends FrameLayout implements Theme.Colorable {

    // The drawing keeps its size on a field of the board, and sticks to the top corner at the end
    private static final int FIELD_WIDTH = 388;
    private static final float RING_X = 290;
    private static final float RING_Y = 40;
    private static final float RING_RADIUS = 64;
    /** The drawing ends above this line, and the texts start below it. */
    private static final int TEXTS_TOP = 206;
    private static final int MIN_HEIGHT = 280;
    /** From the end of the card to 8 before the ring. */
    private static final int ACCOUNT_END = (int) (FIELD_WIDTH - RING_X + RING_RADIUS + 4 + 8);
    private static final float SWING = 12;

    private static final String KEY = "M0 -9a28 28 0 0 1 6 55.3V70h10a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3H6v5h7a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3H6v3a6 6 0 0 1-12 0V46.3A28 28 0 0 1 0 -9zM0 -7a7 7 0 1 0 0 14a7 7 0 1 0 0-14z";
    private static final String DASHED_KEY = "M0 -9a28 28 0 0 1 8 55V98a4 4 0 0 1-4 4h-8a4 4 0 0 1-4-4V46A28 28 0 0 1 0 -9zM8 74h9a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H8";

    /** Where a key hangs, and the piece of the ring that goes over it. */
    private static final class Key {
        final float x, y, angle, scale, avatarRadius;
        final Path arc;
        final AnimatedFloat swing;
        final AnimatedColor color;
        final ImageReceiver avatar = new ImageReceiver();
        final AvatarDrawable placeholder = new AvatarDrawable();
        boolean hangs;
        boolean dashed;
        boolean hasAvatar;

        Key(View parent, float x, float y, float angle, float scale, float avatarRadius, String arc) {
            this.x = x;
            this.y = y;
            this.angle = angle;
            this.scale = scale;
            this.avatarRadius = avatarRadius;
            this.arc = PathParser.createPathFromPathData(arc);
            swing = new AnimatedFloat(parent, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            color = new AnimatedColor(parent, 220, CubicBezierInterpolator.EASE_OUT);
            avatar.setParentView(parent);
            avatar.setRoundRadius(dp(avatarRadius));
        }
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final AvatarDrawable accountDrawable = new AvatarDrawable();
    private final BackupImageView accountAvatar;
    private final LinearLayout accountTexts;
    private final TextView nameView;
    private final TextView currentView;
    private final TextView titleView;
    private final TextView subtitleView;

    private final Path keyPath = PathParser.createPathFromPathData(KEY);
    private final Path dashedKeyPath = PathParser.createPathFromPathData(DASHED_KEY);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // Dashes of the key of the current account are a bit longer, it is drawn larger
    private final DashPathEffect longDashes = new DashPathEffect(new float[]{6, 6}, 0);
    private final DashPathEffect shortDashes = new DashPathEffect(new float[]{5, 5}, 0);

    /** The current account, the next one with a phrase, and one without. */
    private final Key[] keys = {
            new Key(this, 253.3f, 92.4f, 24, 1, 16, "M253.3 92.4A64 64 0 0 1 235.7 73.9"),
            new Key(this, 298.9f, 103.4f, -4, 0.8f, 12, "M298.9 103.4A64 64 0 0 1 273.4 101.8"),
            new Key(this, 337.6f, 82.8f, -20, 0.8f, 0, "M337.6 82.8A64 64 0 0 1 317 98")
    };
    private KeyringPageRows rows;
    /** Set when the colors have to jump and not fade. */
    private boolean snapColors = true;

    KeyringHeroView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        setMinimumHeight(dp(MIN_HEIGHT));
        // The list doesn't clip its rows, and the ring would stick out of the rounded card
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int radius = dp(AppearanceConfig.sectionRadius());
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + radius, radius);
            }
        });

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(8);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStrokeWidth(2.5f);
        dashPaint.setStrokeCap(Paint.Cap.ROUND);

        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        accountAvatar = new BackupImageView(context);
        accountAvatar.setRoundRadius(dp(18));
        addView(accountAvatar, LayoutHelper.createFrame(36, 36, side | Gravity.TOP, 20, 20, 20, 0));

        accountTexts = new LinearLayout(context);
        accountTexts.setOrientation(LinearLayout.VERTICAL);
        accountTexts.setGravity(Gravity.CENTER_VERTICAL);
        accountTexts.setMinimumHeight(dp(36));
        nameView = createText(context, 14, side);
        nameView.setTypeface(AndroidUtilities.bold());
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        accountTexts.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        currentView = createText(context, 14, side);
        currentView.setText(getString(R.string.OEKeyringCurrentAccount));
        accountTexts.addView(currentView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        addView(accountTexts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP,
                rtl ? ACCOUNT_END : 66, 20, rtl ? 66 : ACCOUNT_END, 0));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        titleView = createText(context, 28, side);
        titleView.setTypeface(AndroidUtilities.bold());
        texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        subtitleView = createText(context, 15, side);
        subtitleView.setLineSpacing(dp(2), 1f);
        texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 20, TEXTS_TOP, 20, 20));

        updateColors();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        placeAccountTexts(MeasureSpec.getSize(widthMeasureSpec));
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    /** Beside the avatar, or under it on a screen so narrow that the ring would leave no room for a word. */
    private void placeAccountTexts(int width) {
        float longest = 0;
        for (String word : currentView.getText().toString().split(" ")) {
            longest = Math.max(longest, currentView.getPaint().measureText(word));
        }
        boolean below = longest > width - dp(66) - dp(ACCOUNT_END);
        LayoutParams params = (LayoutParams) accountTexts.getLayoutParams();
        int start = dp(below ? 20 : 66);
        if (LocaleController.isRTL) {
            params.rightMargin = start;
        } else {
            params.leftMargin = start;
        }
        params.topMargin = dp(below ? 62 : 20);
    }

    private static TextView createText(Context context, int size, int side) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setIncludeFontPadding(false);
        view.setGravity(side);
        return view;
    }

    /**
     * @param second the account on the second key, null when no other account has a phrase
     * @param animated false when the page opens, so that nothing moves by itself
     */
    void set(KeyringPageRows rows, KeyringSnapshot.Account current, KeyringSnapshot.Account second, boolean animated) {
        animated &= this.rows != null && SharedConfig.animationsEnabled();
        this.rows = rows;

        TLRPC.User user = UserConfig.getInstance(current.account()).getCurrentUser();
        accountDrawable.setInfo(user);
        accountAvatar.setForUserOrChat(user, accountDrawable);
        nameView.setText(UserObject.getUserName(user));

        boolean dashed = rows.hero() == KeyringPageRows.Hero.NO_PHRASE || rows.hero() == KeyringPageRows.Hero.EMPTY
                || rows.hero() == KeyringPageRows.Hero.PROTECT_FIRST;
        setKey(keys[0], true, dashed, dashed ? null : user, animated);
        setKey(keys[1], rows.secondKey() && second != null, false,
                second == null ? null : UserConfig.getInstance(second.account()).getCurrentUser(), animated);
        setKey(keys[2], rows.thirdKey(), true, null, animated);
        snapColors = !animated;

        switch (rows.hero()) {
            case SAVED:
                setTexts(R.string.OEKeyringSaved, getString(R.string.OEKeyringSavedInfo), animated);
                break;
            case PAUSED:
                setTexts(R.string.OEKeyringPaused, getString(R.string.OEKeyringPausedInfo), animated);
                break;
            case NO_PHRASE:
                setTexts(R.string.OEKeyringNoPhrase, getString(R.string.OEKeyringNoPhraseInfo), animated);
                break;
            case REJECTED:
                setTexts(R.string.OEKeyringRejected,
                        formatString(R.string.OEKeyringRejectedInfo, KeyringText.when(current.rejectedAt())), animated);
                break;
            case EMPTY:
                setTexts(R.string.OEKeyringEmpty, getString(R.string.OEKeyringEmptyInfo), animated);
                break;
            case PROTECT_FIRST:
                setTexts(R.string.OEKeyringNoPhrase, getString(R.string.OEKeyringProtectFirst), animated);
                break;
        }
        invalidate();
    }

    private static void setKey(Key key, boolean hangs, boolean dashed, TLRPC.User user, boolean animated) {
        // A key appears when it is new on the ring, or when a dashed one becomes real
        boolean appears = hangs && (!key.hangs || key.dashed && !dashed);
        if (!animated || appears) {
            key.swing.set(animated ? 1 : 0, true);
        }
        key.hangs = hangs;
        key.dashed = dashed;
        key.hasAvatar = user != null;
        if (user != null) {
            key.placeholder.setInfo(user);
            key.avatar.setForUserOrChat(user, key.placeholder);
        }
    }

    private void setTexts(int title, CharSequence subtitle, boolean animated) {
        CharSequence text = getString(title);
        if (animated) {
            if (!TextUtils.equals(titleView.getText(), text)) {
                fadeIn(titleView);
            }
            if (!TextUtils.equals(subtitleView.getText(), subtitle)) {
                fadeIn(subtitleView);
            }
        }
        titleView.setText(text);
        subtitleView.setText(subtitle);
    }

    private static void fadeIn(View view) {
        view.animate().cancel();
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(220).setInterpolator(CubicBezierInterpolator.EASE_OUT).start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        for (Key key : keys) {
            key.avatar.onAttachedToWindow();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        for (Key key : keys) {
            key.avatar.onDetachedFromWindow();
        }
    }

    @Override
    public void updateColors() {
        int text = color(Theme.key_windowBackgroundWhiteBlackText);
        int muted = color(Theme.key_windowBackgroundWhiteGrayText2);
        nameView.setTextColor(text);
        currentView.setTextColor(muted);
        titleView.setTextColor(text);
        subtitleView.setTextColor(muted);
        // The theme is animated by itself, a second fade on top would lag behind
        snapColors = true;
        invalidate();
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_windowBackgroundWhite);
        colors.add(Theme.key_windowBackgroundGray);
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
        colors.add(Theme.key_text_RedRegular);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (rows == null) {
            return;
        }
        int accent = color(Theme.key_featuredStickers_addButton);
        int card = color(Theme.key_windowBackgroundWhite);
        // Not the color of the icons: it is black in some light themes
        int gray = color(Theme.key_windowBackgroundWhiteGrayText2);
        boolean paused = rows.hero() == KeyringPageRows.Hero.PAUSED;
        int first = keys[0].dashed ? KeyringColors.dashedKey(card, accent)
                : paused ? gray
                : rows.hero() == KeyringPageRows.Hero.REJECTED ? color(Theme.key_text_RedRegular)
                : accent;
        int[] targets = {
                first,
                paused ? KeyringColors.secondGrayKey(card, gray) : KeyringColors.secondKey(card, accent),
                paused ? KeyringColors.secondGrayKey(card, gray) : KeyringColors.dashedKey(card, accent)
        };
        cardPaint.setColor(card);
        ringPaint.setColor(KeyringColors.ring(color(Theme.key_windowBackgroundGray), accent));

        float density = AndroidUtilities.density;
        boolean rtl = LocaleController.isRTL;
        canvas.save();
        if (rtl) {
            canvas.scale(-1, 1, getWidth() / 2f, 0);
        }
        canvas.translate(getWidth() - FIELD_WIDTH * density, 0);

        canvas.save();
        canvas.scale(density, density);
        canvas.drawCircle(RING_X, RING_Y, RING_RADIUS, ringPaint);
        canvas.restore();

        // Each next key lies on the one before it, the current account on top
        for (int i = keys.length - 1; i >= 0; i--) {
            Key key = keys[i];
            int color = key.color.set(targets[i], snapColors);
            float swing = key.swing.set(0) * SWING;
            if (key.hangs) {
                drawKey(canvas, key, i == 0, color, key.angle + swing, density, rtl);
            }
        }
        snapColors = false;

        canvas.scale(density, density);
        for (Key key : keys) {
            if (key.hangs) {
                canvas.drawPath(key.arc, ringPaint);
            }
        }
        canvas.restore();
    }

    private void drawKey(Canvas canvas, Key key, boolean current, int color, float angle, float density, boolean rtl) {
        canvas.save();
        canvas.translate(key.x * density, key.y * density);
        canvas.rotate(angle);
        canvas.scale(key.scale, key.scale);

        canvas.save();
        canvas.scale(density, density);
        if (key.dashed) {
            dashPaint.setColor(color);
            dashPaint.setPathEffect(current ? longDashes : shortDashes);
            canvas.drawPath(dashedKeyPath, cardPaint);
            canvas.drawPath(dashedKeyPath, dashPaint);
        } else {
            fillPaint.setColor(color);
            keyPath.setFillType(Path.FillType.EVEN_ODD);
            canvas.drawPath(keyPath, fillPaint);
        }
        canvas.restore();

        if (key.hasAvatar && !key.dashed) {
            // The radius is meant on screen, without the scale of the key
            float radius = key.avatarRadius * density / key.scale;
            float y = 27 * density;
            if (rtl) {
                // The letters and faces on the keys are not mirrored
                canvas.scale(-1, 1, 0, y);
            }
            key.avatar.setRoundRadius((int) Math.ceil(radius));
            key.avatar.setImageCoords(-radius, y - radius, radius * 2, radius * 2);
            key.avatar.draw(canvas);
        }
        canvas.restore();
    }
}
