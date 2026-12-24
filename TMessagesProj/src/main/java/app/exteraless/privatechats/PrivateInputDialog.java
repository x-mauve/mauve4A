package app.exteraless.privatechats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.TextViewWithLoading;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

import java.util.function.BiConsumer;

/** Asks for the ID, the name or the phrase of a private folder. Stays open while the answer is checked. */
public final class PrivateInputDialog {

    private final AlertDialog dialog;
    private final EditTextBoldCursor field;
    private final TextView errorView;
    private boolean waiting;

    /** The callback gets the text and has to call dismiss() or fail(). Until then the dialog can't be closed by the user. */
    public static void show(BaseFragment fragment, String title, String text, String hint, String value,
                            BiConsumer<PrivateInputDialog, String> done) {
        if (fragment.getParentActivity() != null) {
            new PrivateInputDialog(fragment, title, text, hint, value, done);
        }
    }

    /** Asks for the ID of a folder, new or not. The callback gets one of the right length. */
    public static void askId(BaseFragment fragment, String title, String text, String value,
                             BiConsumer<PrivateInputDialog, String> done) {
        show(fragment, title, text, getString(R.string.OEPrivateChatsIdHint), value, (dialog, id) -> {
            if (FolderText.isId(id)) {
                done.accept(dialog, id);
            } else {
                dialog.fail(getString(R.string.OEPrivateChatsIdHint));
            }
        });
    }

    /** Asks for a new phrase and then to repeat it. The callback has to dismiss the dialog. */
    public static void askNewPhrase(BaseFragment fragment, String title, BiConsumer<PrivateInputDialog, String> done) {
        show(fragment, title, null, getString(R.string.OEPrivateChatsPhraseHint), null, (dialog, phrase) -> {
            if (PhraseKey.isLongEnough(phrase)) {
                dialog.dismiss();
                repeat(fragment, title, phrase, done);
            } else {
                dialog.fail(getString(R.string.OEPrivateChatsPhraseHint));
            }
        });
    }

    private static void repeat(BaseFragment fragment, String title, String phrase,
                               BiConsumer<PrivateInputDialog, String> done) {
        show(fragment, title, null, getString(R.string.OEPrivateChatsRepeatPhrase), null, (dialog, repeated) -> {
            if (PhraseKey.normalize(phrase).equals(PhraseKey.normalize(repeated))) {
                done.accept(dialog, phrase);
            } else {
                dialog.fail(getString(R.string.OEPrivateChatsMismatch));
            }
        });
    }

    private PrivateInputDialog(BaseFragment fragment, String title, String text, String hint, String value,
                               BiConsumer<PrivateInputDialog, String> done) {
        final Context context = fragment.getParentActivity();
        final Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();

        field = new EditTextBoldCursor(context);
        field.lineYFix = true;
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        field.setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourcesProvider));
        field.setHintText(hint);
        // The keyboard shouldn't learn what is typed here, and password managers shouldn't offer to keep it
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        field.setSingleLine(true);
        field.setBackground(null);
        field.setLineColors(Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourcesProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourcesProvider));
        field.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider));
        field.setPadding(0, dp(6), 0, dp(6));
        if (value != null) {
            field.setText(value);
            field.setSelection(field.length());
        }

        errorView = new TextView(context);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        errorView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider));
        errorView.setVisibility(View.INVISIBLE);

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 0));
        layout.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 0));

        final AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setTitle(title);
        if (text != null) {
            builder.setMessage(text);
        }
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.Done), (d, which) -> submit(done));
        builder.setNegativeButton(getString(R.string.Cancel), (d, which) -> dismiss());
        dialog = builder.create();
        dialog.setDismissDialogByButtons(false);
        dialog.setOnShowListener(d -> AndroidUtilities.runOnUIThread(() -> {
            field.requestFocus();
            AndroidUtilities.showKeyboard(field);
        }, 60));
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                // Typing on the keyboard isn't a touch of this window
                PrivateChats.onUserActivity();
            }
        });
        field.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit(done);
                return true;
            }
            return false;
        });
        fragment.showDialog(dialog);
    }

    private void submit(BiConsumer<PrivateInputDialog, String> done) {
        if (!waiting) {
            waiting = true;
            errorView.setVisibility(View.INVISIBLE);
            done.accept(this, field.getText().toString());
            if (waiting && dialog.isShowing()) {
                showProgress(true);
            }
        }
    }

    /** The answer can't be taken back once it's being saved, so nothing but its result closes the dialog. */
    private void showProgress(boolean show) {
        // Cancelable comes last: allowing touches outside turns it on
        dialog.setCanceledOnTouchOutside(!show);
        dialog.setCancelable(!show);
        final View doneButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (doneButton instanceof TextViewWithLoading) {
            ((TextViewWithLoading) doneButton).setLoading(show, true);
            doneButton.setEnabled(!show);
        }
        final View cancelButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (cancelButton != null) {
            cancelButton.setEnabled(!show);
        }
    }

    /** Shows the error and lets the user try again. */
    public void fail(String error) {
        waiting = false;
        showProgress(false);
        errorView.setText(error);
        errorView.setVisibility(View.VISIBLE);
        AndroidUtilities.shakeViewSpring(field, 5);
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void dismiss() {
        AndroidUtilities.hideKeyboard(field);
        dialog.dismiss();
    }
}
