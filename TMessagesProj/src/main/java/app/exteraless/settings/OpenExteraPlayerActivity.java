package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;

import app.exteraless.general.GeneralConfig;
import app.exteraless.player.Md3Player;
import app.exteraless.player.PlayerSheet;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/** Music player settings, opened from Preferences and from General. */
public class OpenExteraPlayerActivity extends BaseNekoSettingsActivity {

    private int queueHeaderRow;
    private int queueBeforePlaylistRow;
    private int queueInfoRow;

    private int styleRow;
    private int styleInfoRow;

    @Override
    public boolean onFragmentCreate() {
        GeneralConfig.init();
        return super.onFragmentCreate();
    }

    // Settings search joins the keys with the search prefix to find the row titles
    @Override
    protected void updateRows() {
        super.updateRows();

        queueHeaderRow = addRow("queueHeader");
        queueBeforePlaylistRow = addRow("queueBeforePlaylist");
        queueInfoRow = addRow();

        boolean style = Md3Player.isAvailable();
        styleRow = style ? addRow("styleTitle") : -1;
        styleInfoRow = style ? addRow() : -1;
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEPlayerSettings);
    }

    @Override
    public int getSearchGuid() {
        return 29000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_filled_data_music;
    }

    @Override
    public String getSearchPrefix() {
        return "OEPlayer";
    }

    @Override
    protected String getKey() {
        return "exteraless_player";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == queueBeforePlaylistRow) {
            boolean enabled = GeneralConfig.queueBeforePlaylist.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
            listAdapter.notifyItemChanged(queueInfoRow);
        } else if (position == styleRow) {
            PlayerSheet.openStyleEditor(this);
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER:
                    ((HeaderCell) holder.itemView).setText(getString(R.string.OEPlayerQueueHeader));
                    break;
                case TYPE_CHECK:
                    ((TextCheckCell) holder.itemView).setTextAndCheck(getString(R.string.OEPlayerQueueBeforePlaylist),
                            GeneralConfig.queueBeforePlaylist(), false);
                    break;
                case TYPE_SETTINGS:
                    ((TextSettingsCell) holder.itemView).setText(getString(R.string.OEPlayerStyleTitle), false);
                    break;
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == styleInfoRow) {
                        cell.setText(getString(R.string.OEPlayerStyleInfo));
                    } else {
                        cell.setText(getString(GeneralConfig.queueBeforePlaylist()
                                ? R.string.OEPlayerQueueBeforePlaylistInfo
                                : R.string.OEPlayerQueueAfterPlaylistInfo));
                    }
                    boolean bottom = position + 1 == rowCount;
                    cell.setBackground(Theme.getThemedDrawable(mContext,
                            bottom ? R.drawable.greydivider_bottom : R.drawable.greydivider,
                            Theme.key_windowBackgroundGrayShadow));
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == queueHeaderRow) {
                return TYPE_HEADER;
            } else if (position == queueBeforePlaylistRow) {
                return TYPE_CHECK;
            } else if (position == styleRow) {
                return TYPE_SETTINGS;
            }
            return TYPE_INFO_PRIVACY;
        }
    }
}
