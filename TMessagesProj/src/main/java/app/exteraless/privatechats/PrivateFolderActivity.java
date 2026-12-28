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
    private int idRow;
    private int nameRow;
    private int phraseRow;
    private int listedRow;
    private int deleteRow;
    private int infoRow;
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
        idRow = addRow();
        nameRow = addRow();
        phraseRow = addRow();
        listedRow = addRow();
        deleteRow = addRow();
        infoRow = addRow();
        hideInSavedRow = addRow();
        hideInSavedInfoRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return PrivateChats.getInstance(currentAccount).openFolderTitle();
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        final PrivateChats privateChats = PrivateChats.getInstance(currentAccount);
        final PrivateFolder folder = privateChats.openFolder();
        if (folder == null) {
            return;
        }
        if (position == openRow) {
            PrivateScreens.openFolder(this);
        } else if (position == idRow) {
            askId(folder);
        } else if (position == nameRow) {
            askName(folder);
        } else if (position == phraseRow) {
            if (folder.handle == null) {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.OEPrivateChatsIdFirst)).show();
            } else if (folder.hasPhrase()) {
                showPhraseOptions();
            } else {
                askPhrase(getString(R.string.OEPrivateChatsSetPhrase), null);
            }
        } else if (position == listedRow) {
            privateChats.setListed(!folder.listed);
            ((TextCheckCell) view).setChecked(!folder.listed);
        } else if (position == deleteRow) {
            confirmDelete();
        } else if (position == hideInSavedRow) {
            privateChats.setHidesInSaved(!privateChats.hidesInSaved());
            ((TextCheckCell) view).setChecked(privateChats.hidesInSaved());
        }
    }

    private void askId(PrivateFolder folder) {
        final String text = getString(folder.handle == null ? R.string.OEPrivateChatsOldIdText : R.string.OEPrivateChatsIdText);
        PrivateInputDialog.askId(this, getString(R.string.OEPrivateChatsId), text, folder.handle, (dialog, id) ->
                PrivateChats.getInstance(currentAccount).setId(id, changed -> {
                    if (changed) {
                        dialog.dismiss();
                        update();
                    } else {
                        dialog.fail(getString(R.string.OEPrivateChatsIdTaken));
                    }
                }));
    }

    private void askName(PrivateFolder folder) {
        final String hint = getString(R.string.OEPrivateChatsNameHint);
        PrivateInputDialog.show(this, getString(R.string.OEPrivateChatsName), null, hint, folder.name, (dialog, name) -> {
            if (FolderText.isName(name)) {
                PrivateChats.getInstance(currentAccount).setName(name);
                dialog.dismiss();
                update();
            } else {
                dialog.fail(hint);
            }
        });
    }

    private void showPhraseOptions() {
        final CharSequence[] items = {
                getString(R.string.OEPrivateChatsChangePhrase),
                getString(R.string.OEPrivateChatsRemovePhrase)
        };
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEPrivateChatsPhrase))
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        askPhrase(getString(R.string.OEPrivateChatsChangePhrase), getString(R.string.OEPrivateChatsPhraseChanged));
                    } else {
                        PrivateChats.getInstance(currentAccount).removePhrase();
                        update();
                    }
                })
                .create());
    }

    private void askPhrase(String title, String success) {
        PrivateInputDialog.askNewPhrase(this, title, (dialog, phrase) ->
                PrivateChats.getInstance(currentAccount).setPhrase(phrase, changed -> {
                    final boolean showing = dialog.isShowing();
                    dialog.dismiss();
                    update();
                    if (changed && showing && success != null) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, success).show();
                    }
                }));
    }

    private void update() {
        actionBar.setTitle(getActionBarTitle());
        listAdapter.notifyDataSetChanged();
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
            final PrivateChats privateChats = PrivateChats.getInstance(currentAccount);
            // Null while the screen of a closed folder is going away
            final PrivateFolder folder = privateChats.openFolder();
            if (position == listedRow) {
                ((TextCheckCell) holder.itemView).setTextAndCheck(getString(R.string.OEPrivateChatsListed),
                        folder != null && folder.listed, true);
            } else if (position == hideInSavedRow) {
                ((TextCheckCell) holder.itemView).setTextAndCheck(getString(R.string.OEPrivateChatsHideInSaved),
                        privateChats.hidesInSaved(), false);
            } else if (holder.getItemViewType() == TYPE_SETTINGS) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                cell.setTextColor(Theme.getColor(position == deleteRow
                        ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
                if (position == openRow) {
                    cell.setText(getString(R.string.OEPrivateChatsOpen), true);
                } else if (position == idRow) {
                    cell.setTextAndValue(getString(R.string.OEPrivateChatsId), valueOf(folder == null ? null : folder.handle), true);
                } else if (position == nameRow) {
                    cell.setTextAndValue(getString(R.string.OEPrivateChatsName), valueOf(folder == null ? null : folder.name), true);
                } else if (position == phraseRow) {
                    cell.setTextAndValue(getString(R.string.OEPrivateChatsPhrase),
                            getString(folder != null && folder.hasPhrase() ? R.string.PasswordOn : R.string.PasswordOff), true);
                } else {
                    cell.setText(getString(R.string.OEPrivateChatsDelete), false);
                }
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                if (position == infoRow) {
                    cell.setText(getString(folder != null && folder.handle == null
                            ? R.string.OEPrivateChatsOldInfo : R.string.OEPrivateChatsListedInfo));
                } else {
                    cell.setText(getString(R.string.OEPrivateChatsHideInSavedInfo));
                }
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        private String valueOf(String text) {
            return text == null ? getString(R.string.OEPrivateChatsNotSet) : text;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == listedRow || position == hideInSavedRow) {
                return TYPE_CHECK;
            }
            return position <= deleteRow ? TYPE_SETTINGS : TYPE_INFO_PRIVACY;
        }
    }
}
