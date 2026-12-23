package app.exteraless.privatechats;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/** Settings of the open private folder. */
public class PrivateFolderActivity extends BaseNekoSettingsActivity implements PrivateScreen {

    private int openRow;
    private int changePhraseRow;
    private int deleteRow;
    private int hideInSavedRow;
    private int hideInSavedInfoRow;

    private boolean screenCreated;

    @Override
    public boolean isPrivateScreen() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        if (!PrivateChats.getInstance(currentAccount).isOpen() || !super.onFragmentCreate()) {
            return false;
        }
        screenCreated = true;
        PrivateChats.getInstance(currentAccount).screenCreated();
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (screenCreated) {
            screenCreated = false;
            PrivateChats.getInstance(currentAccount).screenDestroyed();
        }
    }

    @Override
    protected void updateRows() {
        super.updateRows();

        openRow = addRow();
        changePhraseRow = addRow();
        deleteRow = addRow();
        addRow();
        hideInSavedRow = addRow();
        hideInSavedInfoRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEPrivateChatsFolder);
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == openRow) {
            PrivateScreens.openFolder(this);
        } else if (position == changePhraseRow) {
            changePhrase(null);
        } else if (position == deleteRow) {
            confirmDelete();
        } else if (position == hideInSavedRow) {
            final PrivateChats privateChats = PrivateChats.getInstance(currentAccount);
            privateChats.setHidesInSaved(!privateChats.hidesInSaved());
            ((TextCheckCell) view).setChecked(privateChats.hidesInSaved());
        }
    }

    private void changePhrase(String error) {
        final String title = getString(R.string.OEPrivateChatsChangePhrase);
        PhraseDialog.ask(this, title, error, (dialog, phrase) -> {
            dialog.dismiss();
            PhraseDialog.repeat(this, title, null, phrase, repeatDialog ->
                    PrivateChats.getInstance(currentAccount).changePhrase(phrase, changed -> {
                        final boolean showing = repeatDialog.isShowing();
                        repeatDialog.dismiss();
                        if (changed) {
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                                    getString(R.string.OEPrivateChatsPhraseChanged)).show();
                        } else if (showing) {
                            changePhrase(getString(R.string.OEPrivateChatsPhraseTaken));
                        }
                    }));
        });
    }

    private void confirmDelete() {
        final AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEPrivateChatsDelete))
                .setMessage(getString(R.string.OEPrivateChatsDeleteText))
                .setPositiveButton(getString(R.string.Delete), (d, which) ->
                        PrivateChats.getInstance(currentAccount).deleteFolder())
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        showDialog(dialog);
        dialog.redPositive();
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_CHECK) {
                ((TextCheckCell) holder.itemView).setTextAndCheck(getString(R.string.OEPrivateChatsHideInSaved),
                        PrivateChats.getInstance(currentAccount).hidesInSaved(), false);
            } else if (holder.getItemViewType() == TYPE_SETTINGS) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                cell.setTextColor(Theme.getColor(position == deleteRow
                        ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
                if (position == openRow) {
                    cell.setText(getString(R.string.OEPrivateChatsOpen), true);
                } else if (position == changePhraseRow) {
                    cell.setText(getString(R.string.OEPrivateChatsChangePhrase), true);
                } else {
                    cell.setText(getString(R.string.OEPrivateChatsDelete), false);
                }
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(position == hideInSavedInfoRow ? getString(R.string.OEPrivateChatsHideInSavedInfo) : null);
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == hideInSavedRow) {
                return TYPE_CHECK;
            }
            return position <= deleteRow ? TYPE_SETTINGS : TYPE_INFO_PRIVACY;
        }
    }
}
