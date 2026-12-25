package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ClickableSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.QuoteSpan;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.spoilers.SpoilersTextView;

import java.util.ArrayList;

import app.exteraless.aether.AetherApi;
import app.exteraless.aether.AetherMessage;
import app.exteraless.aether.AetherMessageMapper;
import app.exteraless.aether.AetherOverview;
import app.exteraless.appearance.M3CircularProgress;
import app.exteraless.services.ui.ServiceButtonsCell;

/** The inside of the edit history popup: the title, and under it versions, a spinner or a line of text. */
final class AetherHistoryView extends LinearLayout {

    static final int WIDTH = 280;

    private static final int TEXT_SIZE = 16;
    private static final int SPINNER = 48;
    private static final int SPINNER_STROKE = 5;

    private final Theme.ResourcesProvider resourcesProvider;
    private final int maxHeight;
    private final Runnable onRetry;
    private final FrameLayout contentView;

    /** Starts with the spinner. */
    AetherHistoryView(Context context, Theme.ResourcesProvider resourcesProvider, int maxHeight, Runnable onRetry) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.maxHeight = maxHeight;
        this.onRetry = onRetry;
        setOrientation(VERTICAL);
        ActionBarMenuSubItem title = new ActionBarMenuSubItem(context, true, false, resourcesProvider);
        title.setTextAndIcon(getString(R.string.OEAetherHistory), R.drawable.aether_history_24);
        title.getTextView().setTypeface(AndroidUtilities.bold());
        // Looks like an item of the menu, but does nothing
        title.setBackground(null);
        addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        addView(createGap(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        contentView = new FrameLayout(context);
        addView(contentView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        showLoading();
    }

    private View createGap(Context context) {
        return new ActionBarPopupWindow.GapView(context, resourcesProvider);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int height = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED
                ? maxHeight : Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
        super.onMeasure(MeasureSpec.makeMeasureSpec(dp(WIDTH), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
    }

    void setContentAlpha(float alpha) {
        contentView.setAlpha(alpha);
    }

    private void showLoading() {
        RadialProgressView spinner = new RadialProgressView(getContext(), resourcesProvider);
        spinner.setProgressColorKey(Theme.key_featuredStickers_addButton);
        spinner.setStyle(M3CircularProgress.STYLE_CIRCULAR);
        spinner.setStrokeWidth(SPINNER_STROKE);
        spinner.setSize(dp(SPINNER - SPINNER_STROKE));
        spinner.setContentDescription(getString(R.string.Loading));
        FrameLayout frame = new FrameLayout(getContext());
        frame.addView(spinner, LayoutHelper.createFrame(SPINNER, SPINNER, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 18, 0, 22));
        setContent(frame);
    }

    /** @param overview the last known one, null for none: it names the plan */
    void showHistory(AetherApi.History history, AetherOverview overview) {
        if (!history.hasEarlier() && !history.truncated) {
            showNothing();
            return;
        }
        RecyclerView list = new RecyclerView(getContext());
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        list.setPadding(0, dp(6), 0, dp(6));
        list.setClipToPadding(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setAdapter(new Adapter(history, history.truncated ? AetherText.cutHistory(history, overview) : null));
        setContent(list);
    }

    void showNothing() {
        setContent(createMessage(R.string.OEAetherHistoryNone));
    }

    void showError() {
        LinearLayout view = createMessage(R.string.OEAetherHistoryFailed);
        TextView button = ServiceButtonsCell.createButton(getContext());
        ServiceButtonsCell.setSoftColors(button, resourcesProvider);
        button.setText(getString(R.string.OEAetherTryAgain));
        button.setOnClickListener(v -> {
            showLoading();
            onRetry.run();
        });
        view.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, ServiceButtonsCell.HEIGHT, 0, 14, 0, 0));
        setContent(view);
    }

    private void setContent(View view) {
        // Only grows, or the popup would jump between a spinner and a line of text
        contentView.setMinimumHeight(contentView.getHeight());
        contentView.removeAllViews();
        contentView.addView(view, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
    }

    private LinearLayout createMessage(int text) {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(VERTICAL);
        view.setPadding(dp(24), dp(18), dp(24), dp(22));
        TextView textView = new TextView(getContext());
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        TextViewCompat.setLineHeight(textView, dp(21));
        textView.setGravity(Gravity.CENTER_HORIZONTAL);
        textView.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        textView.setText(getString(text));
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        view.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return view;
    }

    /** Versions, and the note after a gap when there is one. */
    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int TYPE_VERSION = 0;
        private static final int TYPE_NOTE = 1;

        private final AetherApi.History history;
        private final CharSequence note;

        Adapter(AetherApi.History history, CharSequence note) {
            this.history = history;
            this.note = note;
        }

        @Override
        public int getItemCount() {
            return history.versions.size() + (note != null ? 1 : 0);
        }

        @Override
        public int getItemViewType(int position) {
            return position < history.versions.size() ? TYPE_VERSION : TYPE_NOTE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = viewType == TYPE_VERSION ? new VersionView(getContext()) : createNote();
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(view) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.itemView instanceof VersionView) {
                ((VersionView) holder.itemView).bind(history.versions.get(position));
            }
        }

        private View createNote() {
            LinearLayout view = new LinearLayout(getContext());
            view.setOrientation(VERTICAL);
            view.addView(createGap(getContext()), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8, 0, 6, 0, 0));
            TextView text = AetherNote.create(getContext(), resourcesProvider);
            text.setPadding(dp(18), dp(12), dp(18), dp(8));
            text.setText(note);
            view.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            return view;
        }
    }

    /** A text and until when it stood in the message. */
    private final class VersionView extends LinearLayout {

        private final VersionTextView textView;
        private final TextView timeView;

        VersionView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(18), dp(9), dp(18), dp(10));
            int gravity = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;
            textView = new VersionTextView(context, resourcesProvider);
            textView.setGravity(gravity);
            addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            timeView = new TextView(context);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            TextViewCompat.setLineHeight(timeView, dp(18));
            timeView.setGravity(gravity);
            addView(timeView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        }

        void bind(AetherMessage.Version version) {
            textView.setText(format(version));
            ThemeBind.textColor(timeView, version.current ? Theme.key_windowBackgroundWhiteValueText : Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
            timeView.setText(version.current ? getString(R.string.OEAetherHistoryNow) : AetherText.until(version.editedAt));
            // The server may not know when the first ones were replaced
            timeView.setVisibility(version.current || version.editedAt != 0 ? VISIBLE : GONE);
        }

        private CharSequence format(AetherMessage.Version version) {
            TLRPC.TL_message message = AetherMessageMapper.map(version);
            CharSequence text = Emoji.replaceEmoji(new SpannableStringBuilder(message.message), textView.getPaint().getFontMetricsInt(), false);
            MessageObject.addEntitiesToText(text, message.entities, false, true, false, false);
            Spannable result = MessageObject.replaceAnimatedEmoji(text, message.entities, textView.getPaint().getFontMetricsInt());
            // Quotes and code take the text size of chats, and a block of code is even measured with another one than it is drawn with
            result.setSpan(new AbsoluteSizeSpan(TEXT_SIZE, true), 0, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return result;
        }
    }

    /** Text as in a message, with quotes and spoilers, but its links do nothing. */
    private static final class VersionTextView extends SpoilersTextView {

        private ArrayList<QuoteSpan.Block> quotes;
        private Layout quotesLayout;

        VersionTextView(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, TEXT_SIZE);
            TextViewCompat.setLineHeight(this, dp(21));
            ThemeBind.textColor(this, Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
            ThemeBind.linkTextColor(this, Theme.key_windowBackgroundWhiteLinkText, resourcesProvider);
        }

        @Override
        public ClickableSpan hit(int x, int y) {
            return null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Layout layout = getLayout();
            if (quotesLayout != layout) {
                quotesLayout = layout;
                quotes = QuoteSpan.updateQuoteBlocksSpanned(layout, quotes);
            }
            if (quotes != null) {
                canvas.save();
                canvas.translate(getPaddingLeft(), getPaddingTop());
                for (QuoteSpan.Block quote : quotes) {
                    quote.draw(canvas, 0, getWidth() - getPaddingLeft() - getPaddingRight(), getLinkTextColors().getDefaultColor(), 1f, getPaint());
                }
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }
}
