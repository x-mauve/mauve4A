package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.RecyclerListView;

import java.util.Collections;
import java.util.List;

import app.exteraless.privatechats.FolderEntrance;
import app.exteraless.privatechats.PrivateChats;
import app.exteraless.privatechats.PrivateChatsPreviewCell;
import app.exteraless.privatechats.PrivateFolder;
import app.exteraless.privatechats.PrivateFolderActivity;
import app.exteraless.privatechats.PrivateInputDialog;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/** Shows only the folders that the user keeps in the list, and nothing tells that there are others. */
public class OpenExteraPrivateChatsActivity extends BaseNekoSettingsActivity {

    private static final int TYPE_PREVIEW = 100;

    private List<PrivateFolder> folders = Collections.emptyList();

    private int previewRow;
    private int newFolderRow;
    private int openByIdRow;
    private int infoRow;
    private int foldersHeaderRow;
    private int foldersStartRow;
    private int foldersEndRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        folders = PrivateChats.getInstance(currentAccount).listedFolders();
        previewRow = addRow();
        newFolderRow = addRow();
        openByIdRow = addRow();
        infoRow = addRow();
        if (folders.isEmpty()) {
            foldersHeaderRow = foldersStartRow = foldersEndRow = -1;
            return;
        }
        foldersHeaderRow = addRow("foldersHeader");
        foldersStartRow = rowCount;
        for (int i = 0; i < folders.size(); i++) {
            addRow();
        }
        foldersEndRow = addRow();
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
        if (isFolderRow(position)) {
            FolderEntrance.enter(this, folders.get(position - foldersStartRow), this::showFolder);
        } else if (position == newFolderRow) {
            askNewId();
        } else if (position == openByIdRow) {
            askId();
        }
    }

    private boolean isFolderRow(int position) {
        return position >= foldersStartRow && position < foldersStartRow + folders.size();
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

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType != TYPE_PREVIEW) {
                return super.onCreateViewHolder(parent, viewType);
            }
            final View view = new PrivateChatsPreviewCell(mContext);
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_TEXT) {
                bindText((TextCell) holder.itemView, position);
            } else if (holder.getItemViewType() == TYPE_HEADER) {
                ((HeaderCell) holder.itemView).setText(getString(R.string.OEPrivateChatsListHeader));
            } else if (position == infoRow) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(getString(R.string.OEPrivateChatsInfo));
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        private void bindText(TextCell cell, int position) {
            if (position == newFolderRow) {
                cell.setTextAndIcon(getString(R.string.OEPrivateChatsNewFolder), R.drawable.msg_addfolder, true);
            } else if (position == openByIdRow) {
                cell.setTextAndIcon(getString(R.string.OEPrivateChatsOpenById), R.drawable.msg_search, false);
            } else {
                final int index = position - foldersStartRow;
                final PrivateFolder folder = folders.get(index);
                final boolean divider = index < folders.size() - 1;
                if (folder.hasPhrase()) {
                    // The number of chats is behind the phrase too
                    cell.setTextAndIcon(title(folder), R.drawable.msg_secret, divider);
                } else {
                    cell.setTextAndValueAndIcon(title(folder),
                            LocaleController.formatPluralString("Chats", folder.peers.size()),
                            R.drawable.msg_folders, divider);
                }
            }
            // Only after setTextAndIcon*, which reset both
            cell.setImageLeft(21);
            cell.setOffsetFromImage(71);
        }

        private String title(PrivateFolder folder) {
            if (folder.name != null) {
                return folder.name;
            }
            return folder.handle != null ? folder.handle : getString(R.string.OEPrivateChatsFolder);
        }

        @Override
        public int getItemViewType(int position) {
            if (position == previewRow) {
                return TYPE_PREVIEW;
            }
            if (position == foldersHeaderRow) {
                return TYPE_HEADER;
            }
            if (position == foldersEndRow) {
                return TYPE_SHADOW;
            }
            return position == infoRow ? TYPE_INFO_PRIVACY : TYPE_TEXT;
        }
    }
}
