package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;

import app.exteraless.privatechats.PrivateChats;
import app.exteraless.privatechats.PrivateFolderActivity;
import app.exteraless.privatechats.PrivateInputDialog;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/** Looks the same with and without folders, so it doesn't tell whether there are any. */
public class OpenExteraPrivateChatsActivity extends BaseNekoSettingsActivity {

    private int openOrCreateRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        openOrCreateRow = addRow();
        addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEPrivateChats);
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == openOrCreateRow) {
            askPhrase();
        }
    }

    private void askPhrase() {
        PrivateInputDialog.show(this, getString(R.string.OEPrivateChatsPhrase), null,
                getString(R.string.OEPrivateChatsPhraseHint), null, (dialog, phrase) -> {
                    if (!PrivateChats.isLongEnough(phrase)) {
                        dialog.fail(getString(R.string.OEPrivateChatsPhraseHint));
                        return;
                    }
                    PrivateChats.getInstance(currentAccount).unlock(phrase, found -> {
                        if (!dialog.isShowing()) {
                            return;
                        }
                        dialog.dismiss();
                        if (found) {
                            presentFragment(new PrivateFolderActivity());
                        } else {
                            askToCreate(phrase);
                        }
                    });
                });
    }

    private void askToCreate(String phrase) {
        PrivateInputDialog.repeat(this, getString(R.string.OEPrivateChatsCreateTitle),
                getString(R.string.OEPrivateChatsCreateText), phrase, (dialog, repeated) ->
                        PrivateChats.getInstance(currentAccount).create(phrase, () -> {
                            if (dialog.isShowing()) {
                                dialog.dismiss();
                                presentFragment(new PrivateFolderActivity());
                            }
                        }));
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_SETTINGS) {
                ((TextSettingsCell) holder.itemView).setText(getString(R.string.OEPrivateChatsOpenOrCreate), false);
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(getString(R.string.OEPrivateChatsInfo));
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        @Override
        public int getItemViewType(int position) {
            return position == openOrCreateRow ? TYPE_SETTINGS : TYPE_INFO_PRIVACY;
        }
    }
}
