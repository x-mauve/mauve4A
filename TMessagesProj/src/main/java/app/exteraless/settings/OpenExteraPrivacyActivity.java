package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

/** Privacy settings of mauve, opened from Preferences. */
public class OpenExteraPrivacyActivity extends BaseNekoSettingsActivity {

    private int privateChatsRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        privateChatsRow = addRow("privateChats");
        addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEPrivacy);
    }

    @Override
    public int getSearchGuid() {
        return 30000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_secret;
    }

    @Override
    public String getSearchPrefix() {
        return "OEPrivacy";
    }

    @Override
    protected String getKey() {
        return "exteraless_privacy";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == privateChatsRow) {
            presentFragment(new OpenExteraPrivateChatsActivity());
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            if (holder.getItemViewType() == TYPE_SETTINGS) {
                ((TextSettingsCell) holder.itemView).setText(getString(R.string.OEPrivateChats), false);
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(null);
                cell.setBackground(Theme.getThemedDrawable(mContext,
                        R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
            }
        }

        @Override
        public int getItemViewType(int position) {
            return position == privateChatsRow ? TYPE_SETTINGS : TYPE_INFO_PRIVACY;
        }
    }
}
