package app.exteraless.aether.ui;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.CheckBoxCell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.exteraless.aether.AetherChats;

import static org.telegram.messenger.AndroidUtilities.dp;

/** "Also remove from mauve" in the dialogs that delete messages and chats. Off every time a dialog opens. */
public final class RemoveFromMauveCheck {

    private final int account;
    private final List<Long> dialogIds;
    private int from;
    private int to;
    private boolean checked;

    private RemoveFromMauveCheck(int account, List<Long> dialogIds) {
        this.account = account;
        this.dialogIds = dialogIds;
    }

    /** Null when none of the chats is live: there is nothing to offer. */
    public static RemoveFromMauveCheck forChats(int account, List<Long> dialogIds) {
        List<Long> live = new ArrayList<>();
        for (long dialogId : dialogIds) {
            // An earlier choice may have been undone together with the clearing
            AetherChats.forgetRemoval(account, dialogId);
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
    public static void confirm(BaseFragment fragment, long dialogId, ArrayList<Integer> ids, Runnable onRemove,
                               Runnable onDismiss, Theme.ResourcesProvider resourcesProvider) {
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), resourcesProvider)
                .setTitle(LocaleController.getString(R.string.OEAetherRemoveTitle))
                .setMessage(LocaleController.getString(ids.size() == 1 ? R.string.OEAetherRemoveText : R.string.OEAetherRemoveTextSeveral))
                .setPositiveButton(LocaleController.getString(R.string.OEAetherRemove), (dialog, which) -> {
                    AetherChats.removeDeleted(fragment.getCurrentAccount(), dialogId, ids);
                    if (onRemove != null) {
                        onRemove.run();
                    }
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null);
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

    /** Only these dates, as Telegram takes them: without both ends. The whole chat up to now by default. */
    public RemoveFromMauveCheck dates(int from, int to) {
        this.from = from;
        this.to = to;
        return this;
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

    /** The line under the checkbox, for deleting messages only. */
    public TextView createNote(Context context, Theme.ResourcesProvider resourcesProvider, boolean several) {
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
     * Removes when checked, then runs next. The person can still undo the clearing for a few seconds, so
     * the messages are removed when Telegram really clears the chat.
     */
    public MessagesStorage.BooleanCallback wrap(MessagesStorage.BooleanCallback next) {
        return param -> {
            if (checked) {
                for (long dialogId : dialogIds) {
                    AetherChats.removeWhenCleared(account, dialogId, from, to);
                }
            }
            if (next != null) {
                next.run(param);
            }
        };
    }
}
