package app.exteraless.aether.ui;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.exteraless.aether.AetherChats;

import static org.telegram.messenger.AndroidUtilities.dp;

/** "Also remove from mauve" in the dialogs that delete messages and chats. Off every time a dialog opens. */
public final class RemoveFromMauveCheck {

    private final int account;
    private final List<Long> dialogIds;
    private boolean checked;

    private RemoveFromMauveCheck(int account, List<Long> dialogIds) {
        this.account = account;
        this.dialogIds = dialogIds;
    }

    /** Null when none of the chats is live: there is nothing to offer. */
    public static RemoveFromMauveCheck forChats(int account, List<Long> dialogIds) {
        List<Long> live = new ArrayList<>();
        for (long dialogId : dialogIds) {
            if (AetherChats.isLive(account, dialogId)) {
                live.add(dialogId);
            }
        }
        return live.isEmpty() ? null : new RemoveFromMauveCheck(account, live);
    }

    public static RemoveFromMauveCheck forChats(int account, long dialogId) {
        return forChats(account, Collections.singletonList(dialogId));
    }

    /**
     * Asks before messages that are deleted already leave this phone. Telegram isn't told: it has nothing
     * to delete anymore.
     */
    public static AlertDialog.Builder confirmation(Context context, int account, long dialogId, ArrayList<Integer> ids,
                                                   Runnable onRemove, Theme.ResourcesProvider resourcesProvider) {
        return new AlertDialog.Builder(context, resourcesProvider)
                .setTitle(LocaleController.getString(R.string.OEAetherRemoveTitle))
                .setMessage(LocaleController.getString(ids.size() == 1 ? R.string.OEAetherRemoveText : R.string.OEAetherRemoveTextSeveral))
                .setPositiveButton(LocaleController.getString(R.string.OEAetherRemove), (dialog, which) -> {
                    AetherChats.removeDeleted(account, dialogId, ids);
                    if (onRemove != null) {
                        onRemove.run();
                    }
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null);
    }

    public static void confirm(BaseFragment fragment, long dialogId, ArrayList<Integer> ids, Runnable onRemove,
                               Runnable onDismiss, Theme.ResourcesProvider resourcesProvider) {
        AlertDialog.Builder builder = confirmation(fragment.getParentActivity(), fragment.getCurrentAccount(), dialogId, ids, onRemove, resourcesProvider);
        if (onDismiss != null) {
            // Goes together with the dim behind the menu of the message
            builder.setDimAlpha(.5f);
            builder.setOnPreDismissListener(dialog -> onDismiss.run());
        }
        AlertDialog alert = builder.create();
        fragment.showDialog(alert);
        // The buttons are there only now
        alert.makeRed(AlertDialog.BUTTON_POSITIVE);
    }

    /**
     * Puts the checkbox and the line below the checkboxes that a dialog for deleting messages has already.
     *
     * @param stays whether the message stays on this screen without the tick. A topic of a bot shows no deleted
     *              ones, so the line would promise too much there
     */
    public void addTo(FrameLayout checks, Theme.ResourcesProvider resourcesProvider, boolean several, boolean stays) {
        int top = 48 * checks.getChildCount();
        checks.addView(createCell(checks.getContext(), resourcesProvider), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP | Gravity.LEFT, 0, top, 0, 0));
        if (stays) {
            checks.addView(createNote(checks.getContext(), resourcesProvider, several), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 0, top + 48, 0, 0));
        }
    }

    public CheckBoxCell createCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        CheckBoxCell cell = new CheckBoxCell(context, 1, resourcesProvider);
        cell.setBackground(Theme.getSelectorDrawable(false));
        cell.setText(LocaleController.getString(R.string.OEAetherAlsoRemove), "", false, false);
        cell.setPadding(LocaleController.isRTL ? dp(16) : dp(8), 0, LocaleController.isRTL ? dp(8) : dp(16), 0);
        cell.setOnClickListener(v -> {
            checked = !checked;
            cell.setChecked(checked, true);
        });
        return cell;
    }

    private static TextView createNote(Context context, Theme.ResourcesProvider resourcesProvider, boolean several) {
        TextView note = new TextView(context);
        note.setText(LocaleController.getString(several ? R.string.OEAetherAlsoRemoveNoteSeveral : R.string.OEAetherAlsoRemoveNote));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        note.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider));
        note.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        // Under the text of the checkbox
        int start = dp(8 + 46);
        int end = dp(24);
        note.setPadding(LocaleController.isRTL ? end : start, 0, LocaleController.isRTL ? start : end, 0);
        return note;
    }

    public boolean isChecked() {
        return checked;
    }

    /**
     * For clearing whole chats: notes the choice, then runs next. The person can still undo the clearing for
     * a few seconds, so the messages are removed when Telegram really clears the chat.
     */
    public MessagesStorage.BooleanCallback wrap(MessagesStorage.BooleanCallback next) {
        return param -> {
            for (long dialogId : dialogIds) {
                AetherChats.removeWhenCleared(account, dialogId, checked);
            }
            if (next != null) {
                next.run(param);
            }
        };
    }
}
