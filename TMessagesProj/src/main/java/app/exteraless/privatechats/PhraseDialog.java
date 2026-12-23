package app.exteraless.privatechats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Asks for the phrase of a private folder. Stays open while the phrase is checked. */
public final class PhraseDialog {

    private final AlertDialog dialog;
    private final EditTextBoldCursor field;
    private final TextView errorView;
    private boolean checking;

    /** The callback has to dismiss the dialog. */
    public static void ask(BaseFragment fragment, String title, String error, BiConsumer<PhraseDialog, String> done) {
        show(fragment, title, null, getString(R.string.OEPrivateChatsPhraseHint), error, (dialog, phrase) -> {
            if (PrivateChats.isLongEnough(phrase)) {
                dialog.checking = true;
                done.accept(dialog, phrase);
            } else {
                dialog.showError(getString(R.string.OEPrivateChatsPhraseHint));
            }
        });
    }

    /** Asks for the same phrase again. The callback has to dismiss the dialog. */
    public static void repeat(BaseFragment fragment, String title, String text, String phrase, Consumer<PhraseDialog> done) {
        show(fragment, title, text, getString(R.string.OEPrivateChatsRepeatPhrase), null, (dialog, repeated) -> {
            if (PhraseKey.normalize(phrase).equals(PhraseKey.normalize(repeated))) {
                dialog.checking = true;
                done.accept(dialog);
            } else {
                dialog.showError(getString(R.string.OEPrivateChatsMismatch));
            }
        });
    }

    private static void show(BaseFragment fragment, String title, String text, String hint, String error,
                             BiConsumer<PhraseDialog, String> done) {
        if (fragment.getParentActivity() != null) {
            new PhraseDialog(fragment, title, text, hint, error, done);
        }
    }

    private PhraseDialog(BaseFragment fragment, String title, String text, String hint, String error,
                         BiConsumer<PhraseDialog, String> done) {
        final Context context = fragment.getParentActivity();
        final Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();

        field = new EditTextBoldCursor(context);
        field.lineYFix = true;
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        field.setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourcesProvider));
        field.setHintText(hint);
        // The keyboard shouldn't learn the phrase, and password managers shouldn't offer to keep it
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

        errorView = new TextView(context);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        errorView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider));
        errorView.setText(error);
        errorView.setVisibility(error == null ? View.INVISIBLE : View.VISIBLE);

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
        field.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit(done);
                return true;
            }
            return false;
        });
        fragment.showDialog(dialog);
    }

    private void submit(BiConsumer<PhraseDialog, String> done) {
        if (!checking) {
            errorView.setVisibility(View.INVISIBLE);
            done.accept(this, field.getText().toString());
        }
    }

    private void showError(String error) {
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
