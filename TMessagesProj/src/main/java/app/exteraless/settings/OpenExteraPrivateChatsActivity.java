package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;

import java.util.Collections;
import java.util.List;

import app.exteraless.privatechats.FolderEntrance;
import app.exteraless.privatechats.PrivateChats;
import app.exteraless.privatechats.PrivateFolder;
import app.exteraless.privatechats.PrivateFolderActivity;
import app.exteraless.privatechats.PrivateInputDialog;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/** Shows only the folders that the user keeps in the list, and nothing tells that there are others. */
public class OpenExteraPrivateChatsActivity extends BaseNekoSettingsActivity {

    private List<PrivateFolder> folders = Collections.emptyList();

    private int foldersEndRow;
    private int newFolderRow;
    private int openByIdRow;
    private int infoRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        folders = PrivateChats.getInstance(currentAccount).listedFolders();
        for (int i = 0; i < folders.size(); i++) {
            addRow();
        }
        foldersEndRow = folders.isEmpty() ? -1 : addRow();
        newFolderRow = addRow();
        openByIdRow = addRow();
        infoRow = addRow();
    }

    @Override
    public void onResume() {
        // The folder that was open may have been renamed, taken off the list or deleted
        updateRows();
        super.onResume();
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
        if (position < folders.size()) {
            FolderEntrance.enter(this, folders.get(position), this::showFolder);
        } else if (position == newFolderRow) {
            askNewId();
        } else if (position == openByIdRow) {
            askId();
        }
    }

    private void showFolder() {
        presentFragment(new PrivateFolderActivity());
    }

    private void askNewId() {
        PrivateInputDialog.askId(this, getString(R.string.OEPrivateChatsCreateTitle),
                getString(R.string.OEPrivateChatsIdText), null, (dialog, id) ->
                        PrivateChats.getInstance(currentAccount).add(id, added -> {
                            if (!added) {
                                dialog.fail(getString(R.string.OEPrivateChatsIdTaken));
                                return;
                            }
                            updateRows();
                            listAdapter.notifyDataSetChanged();
                            if (dialog.isShowing()) {
                                dialog.dismiss();
                                showFolder();
                            }
                        }));
    }

    private void askId() {
        PrivateInputDialog.show(this, getString(R.string.OEPrivateChatsOpenById), null,
                getString(R.string.OEPrivateChatsId), null, (dialog, text) -> {
                    final PrivateChats privateChats = PrivateChats.getInstance(currentAccount);
                    final PrivateFolder folder = privateChats.findFolder(text);
                    if (folder != null) {
                        dialog.dismiss();
                        FolderEntrance.enter(this, folder, this::showFolder);
                    } else if (privateChats.hasOldFolders() && PrivateChats.canBeOldPhrase(text)) {
                        privateChats.unlockOld(text, found -> {
                            if (!dialog.isShowing()) {
                                return;
                            }
                            if (found) {
                                dialog.dismiss();
                                showFolder();
                            } else {
                                dialog.fail(getString(R.string.OEPrivateChatsIdUnknown));
                            }
                        });
                    } else {
                        dialog.fail(getString(R.string.OEPrivateChatsIdUnknown));
                    }
                });
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_SETTINGS) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (position == newFolderRow) {
                    cell.setText(getString(R.string.OEPrivateChatsNewFolder), true);
                } else if (position == openByIdRow) {
                    cell.setText(getString(R.string.OEPrivateChatsOpenById), false);
                } else {
                    cell.setText(title(folders.get(position)), position < folders.size() - 1);
                }
            } else if (position == infoRow) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(getString(R.string.OEPrivateChatsInfo));
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        private String title(PrivateFolder folder) {
            if (folder.name != null) {
                return folder.name;
            }
            return folder.handle != null ? folder.handle : getString(R.string.OEPrivateChatsFolder);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == foldersEndRow) {
                return TYPE_SHADOW;
            }
            return position == infoRow ? TYPE_INFO_PRIVACY : TYPE_SETTINGS;
        }
    }
}
