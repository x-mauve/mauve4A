package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

/** The top of the Cloud Backup screen: a cloud with the backup account in its orbit. */
final class OrbitBackupHeaderView extends LinearLayout implements Theme.Colorable {

    private static final int RING = 150;
    private static final int CLOUD = 88;
    private static final int AVATAR = 36;
    private static final int AVATAR_X = 54;
    private static final int AVATAR_Y = 41;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable cloudIcon;
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final FrameLayout orbitView;
    private final BackupImageView avatarView;
    private final TextView titleView;
    private final TextView subtitleView;

    OrbitBackupHeaderView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(0, 0, 0, dp(8));

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2));
        cloudIcon = ContextCompat.getDrawable(context, R.drawable.orbit_cloud_24).mutate();
        int side = LocaleController.isRTL ? -1 : 1;

        orbitView = new FrameLayout(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f;
                float y = getHeight() / 2f;
                canvas.drawCircle(x, y, (dp(RING) - ringPaint.getStrokeWidth()) / 2f, ringPaint);
                canvas.drawCircle(x, y, dp(CLOUD) / 2f, accentPaint);
                int half = dp(22);
                cloudIcon.setBounds((int) x - half, (int) y - half, (int) x + half, (int) y + half);
                cloudIcon.draw(canvas);
                if (avatarView.getVisibility() == VISIBLE) {
                    canvas.drawCircle(x + side * dp(AVATAR_X), y + dp(AVATAR_Y), dp(AVATAR / 2 + 5), gapPaint);
                }
            }
        };
        orbitView.setWillNotDraw(false);
        avatarView = new BackupImageView(context);
        avatarView.setRoundRadius(dp(AVATAR / 2));
        avatarView.setTranslationX(side * dp(AVATAR_X));
        avatarView.setTranslationY(dp(AVATAR_Y));
        orbitView.addView(avatarView, LayoutHelper.createFrame(AVATAR, AVATAR, Gravity.CENTER));
        addView(orbitView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, RING));

        titleView = createText(context, 22);
        titleView.setTypeface(AndroidUtilities.bold());
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 6, 32, 0));
        subtitleView = createText(context, 15);
        subtitleView.setLineSpacing(dp(2), 1f);
        addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 4, 32, 0));
        updateColors();
    }

    private static TextView createText(Context context, int size) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    /** @param user the owner of the backup, null when no account is connected */
    void set(TLRPC.User user, CharSequence title, CharSequence subtitle) {
        avatarView.setVisibility(user != null ? VISIBLE : GONE);
        if (user != null) {
            avatarDrawable.setInfo(user);
            avatarView.setForUserOrChat(user, avatarDrawable);
        }
        titleView.setText(title);
        subtitleView.setText(subtitle);
        subtitleView.setVisibility(TextUtils.isEmpty(subtitle) ? GONE : VISIBLE);
        orbitView.invalidate();
    }

    @Override
    public void updateColors() {
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        int background = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider);
        ringPaint.setColor(ColorUtils.blendARGB(background, accent, 0.30f));
        accentPaint.setColor(accent);
        gapPaint.setColor(background);
        cloudIcon.setColorFilter(new PorterDuffColorFilter(
                Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider), PorterDuff.Mode.SRC_IN));
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
        orbitView.invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_featuredStickers_buttonText);
        colors.add(Theme.key_windowBackgroundGray);
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
    }
}
