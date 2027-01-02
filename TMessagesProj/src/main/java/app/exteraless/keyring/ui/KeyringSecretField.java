package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Arrays;
import java.util.HashSet;

/** One line for a secret: label, field, eye, hint. */
public final class KeyringSecretField extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView labelView;
    private final Input input;
    private final ImageView eyeView;
    private final View lineView;
    private final TextView hintView;

    private CharSequence hint;
    private CharSequence error;
    private boolean shown;
    private boolean wiping;
    private Runnable onChange;
    private Runnable onDone;

    public KeyringSecretField(Context context, CharSequence label, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        boolean rtl = LocaleController.isRTL;
        int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        labelView = new TextView(context);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        labelView.setTypeface(AndroidUtilities.bold());
        labelView.setGravity(side);
        labelView.setText(label);
        addView(labelView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        input = new Input(context);
        input.setGravity(side | Gravity.CENTER_VERTICAL);
        input.setContentDescription(label);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (wiping) {
                    return;
                }
                setError(null);
                if (onChange != null) {
                    onChange.run();
                }
            }
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (onDone == null || event != null && event.getAction() != android.view.KeyEvent.ACTION_DOWN) {
                return false;
            }
            onDone.run();
            return true;
        });

        eyeView = new ImageView(context);
        eyeView.setScaleType(ImageView.ScaleType.CENTER);
        eyeView.setImageResource(R.drawable.keyring_show_24);
        eyeView.setContentDescription(getString(R.string.OEKeyringEye));
        eyeView.setOnClickListener(v -> setShown(!shown));
        eyeView.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.ToggleButton");
                info.setCheckable(true);
                info.setChecked(shown);
            }
        });

        LinearLayout row = new LinearLayout(context);
        LayoutParams inputParams = LayoutHelper.createLinear(0, 44, 1f);
        LayoutParams eyeParams = LayoutHelper.createLinear(44, 44, rtl ? -10 : 0, 0, rtl ? 0 : -10, 0);
        if (rtl) {
            row.addView(eyeView, eyeParams);
            row.addView(input, inputParams);
        } else {
            row.addView(input, inputParams);
            row.addView(eyeView, eyeParams);
        }
        row.setClipChildren(false);
        setClipChildren(false);
        addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));

        lineView = new View(context);
        addView(lineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 2));

        hintView = new TextView(context);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hintView.setGravity(side);
        addView(hintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        setShown(false);
        showHint();
    }

    public void setHint(CharSequence hint) {
        this.hint = hint;
        showHint();
    }

    /** Null for none. Shakes the field when set. */
    public void setError(CharSequence error) {
        if (error == null && this.error == null) {
            return;
        }
        this.error = error;
        showHint();
        if (error != null) {
            AndroidUtilities.shakeView(this);
            hintView.announceForAccessibility(error);
        }
    }

    /** Of the field itself, not a copy. */
    public CharSequence text() {
        return input.getText();
    }

    /** The text as an array, which the caller wipes. Wipes the field. */
    public char[] take() {
        Editable text = input.getText();
        char[] taken = new char[text.length()];
        text.getChars(0, taken.length, taken, 0);
        wiping = true;
        try {
            wipe(text);
        } finally {
            wiping = false;
        }
        if (onChange != null) {
            onChange.run();
        }
        return taken;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** The key of the keyboard. */
    public void setOnDone(Runnable onDone) {
        this.onDone = onDone;
    }

    public void focus() {
        input.requestFocus();
        AndroidUtilities.showKeyboard(input);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        input.setEnabled(enabled);
        eyeView.setEnabled(enabled);
    }

    private void setShown(boolean shown) {
        this.shown = shown;
        int start = input.getSelectionStart();
        int end = input.getSelectionEnd();
        Editable old = input.getText();
        input.setTransformationMethod(shown ? null : PasswordTransformationMethod.getInstance());
        if (input.getText() != old) {
            // Most versions of Android copy the text for this, and the field no longer listens to the old one
            old.clearSpans();
            wipe(old);
            input.forgetUndo();
        }
        input.setSelection(Math.max(0, start), Math.max(0, end));
        input.setLongClickable(shown);
        updateColors();
    }

    /** Clearing alone leaves the characters in the buffer. */
    private static void wipe(Editable text) {
        char[] blank = new char[text.length()];
        Arrays.fill(blank, ' ');
        text.replace(0, blank.length, new String(blank));
        text.clear();
    }

    private void showHint() {
        CharSequence text = error != null ? error : hint;
        hintView.setText(text);
        hintView.setVisibility(text == null ? GONE : VISIBLE);
        updateColors();
    }

    @Override
    public void updateColors() {
        int accent = color(error != null ? Theme.key_text_RedRegular : Theme.key_featuredStickers_addButton);
        int muted = color(Theme.key_dialogTextGray3);
        labelView.setTextColor(accent);
        lineView.setBackgroundColor(accent);
        input.setTextColor(color(Theme.key_dialogTextBlack));
        input.setHighlightColor(Theme.multAlpha(accent, 0.3f));
        input.setCursorColor(accent);
        eyeView.setColorFilter(shown ? color(Theme.key_featuredStickers_addButton) : muted, PorterDuff.Mode.SRC_IN);
        eyeView.setBackground(Theme.createSelectorDrawable(color(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
        hintView.setTextColor(error != null ? accent : muted);
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_text_RedRegular);
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_dialogTextGray3);
        colors.add(Theme.key_dialogTextBlack);
        colors.add(Theme.key_listSelector);
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    /** Not one of the app's own fields: they keep copies of the text for their effects. */
    @SuppressLint("AppCompatCustomView")
    private final class Input extends EditText {

        private final ActionMode.Callback whenShown = new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                return shown;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        };

        Input(Context context) {
            super(context);
            setBackground(null);
            setPadding(0, 0, 0, 0);
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            // A password field takes a monospaced font by itself
            setTypeface(Typeface.DEFAULT);
            setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
            }
            setSaveEnabled(false);
            setCustomSelectionActionModeCallback(whenShown);
            setCustomInsertionActionModeCallback(whenShown);
            forgetUndo();
        }

        /** Undo watches the text through a filter that TextView adds to each new text, and would keep what was typed. */
        void forgetUndo() {
            getText().setFilters(new InputFilter[0]);
        }

        @Override
        public boolean onTextContextMenuItem(int id) {
            if (id == android.R.id.undo || id == android.R.id.redo) {
                return false;
            }
            return super.onTextContextMenuItem(id);
        }

        void setCursorColor(int color) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                GradientDrawable cursor = new GradientDrawable();
                cursor.setColor(color);
                cursor.setSize(dp(2), 0);
                setTextCursorDrawable(cursor);
            }
        }
    }
}
