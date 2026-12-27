package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.DebugSettingsActivity;
import org.telegram.ui.ProfileActivity;

import java.io.File;

import app.exteraless.debug.EnergyProfiler;
import app.exteraless.debug.JankProfiler;
import app.exteraless.debug.PlayerCallsDebug;
import app.exteraless.debug.PluginToggleTrace;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;
import tw.nekomimi.nekogram.utils.AndroidUtil;
import tw.nekomimi.nekogram.utils.ShareUtil;

/** Logs, profilers and the Telegram debug menu. */
public class OpenExteraDebugActivity extends BaseNekoSettingsActivity {

    private int logsHeaderRow;
    private int logsRow;
    private int sendLogsRow;
    private int sendLastLogsRow;
    private int clearLogsRow;
    private int logsDividerRow;

    private int toolsHeaderRow;
    private int jankProfilerRow;
    private int jankReportRow;
    private int energyProfilerRow;
    private int energyReportRow;
    private int playerCallsLogRow;
    private int playerCallsBlockRow;
    private int playerCallsOffRow;
    private int pluginToggleLogRow;
    private int toolsDividerRow;

    private int telegramMenuRow;
    private int bottomDividerRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        logsHeaderRow = addRow("logsHeader");
        logsRow = addRow("logs");
        final boolean logs = BuildVars.LOGS_ENABLED || BuildVars.DEBUG_PRIVATE_VERSION;
        sendLogsRow = logs ? addRow() : -1;
        sendLastLogsRow = logs ? addRow() : -1;
        clearLogsRow = logs ? addRow() : -1;
        logsDividerRow = addRow();

        final boolean tools = BuildConfig.DEBUG_TOOLS;
        final int playerCalls = tools ? PlayerCallsDebug.getMode() : PlayerCallsDebug.OFF;
        toolsHeaderRow = tools ? addRow("toolsHeader") : -1;
        jankProfilerRow = tools ? addRow() : -1;
        jankReportRow = tools && !JankProfiler.isRunning() && JankProfiler.getLastReport() != null ? addRow() : -1;
        energyProfilerRow = tools ? addRow() : -1;
        energyReportRow = tools && (EnergyProfiler.isRunning() || EnergyProfiler.getLastReport() != null) ? addRow() : -1;
        playerCallsLogRow = tools && playerCalls != PlayerCallsDebug.LOG ? addRow() : -1;
        playerCallsBlockRow = tools && playerCalls != PlayerCallsDebug.BLOCK ? addRow() : -1;
        playerCallsOffRow = tools && playerCalls != PlayerCallsDebug.OFF ? addRow() : -1;
        pluginToggleLogRow = tools && PluginToggleTrace.getLog() != null ? addRow() : -1;
        toolsDividerRow = tools ? addRow() : -1;

        telegramMenuRow = addRow("telegramMenu");
        bottomDividerRow = addRow();
    }

    private void rebuildRows() {
        updateRows();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEGeneralDebug);
    }

    @Override
    public int getSearchGuid() {
        return 23500;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.bug_solar;
    }

    @Override
    public String getSearchPrefix() {
        return "OEDebug";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        final Activity activity = getParentActivity();
        if (activity == null) {
            return;
        }
        if (position == logsRow) {
            AndroidUtil.toggleLogs();
            rebuildRows();
        } else if (position == sendLogsRow) {
            ProfileActivity.sendLogs(activity, false);
        } else if (position == sendLastLogsRow) {
            ProfileActivity.sendLogs(activity, true);
        } else if (position == clearLogsRow) {
            FileLog.cleanupLogs();
        } else if (position == jankProfilerRow) {
            if (JankProfiler.isRunning()) {
                JankProfiler.stop(file -> shareReport(activity, file));
            } else {
                JankProfiler.start(activity);
                showStarted(R.string.OEProfilerStarted);
            }
            rebuildRows();
        } else if (position == jankReportRow) {
            shareReport(activity, JankProfiler.getLastReport());
        } else if (position == energyProfilerRow) {
            if (EnergyProfiler.isRunning()) {
                EnergyProfiler.stop(file -> shareReport(activity, file));
            } else {
                EnergyProfiler.start(activity);
                showStarted(R.string.OEEnergyProfilerStarted);
            }
            rebuildRows();
        } else if (position == energyReportRow) {
            if (EnergyProfiler.isRunning()) {
                EnergyProfiler.shareCurrent(file -> shareReport(activity, file));
            } else {
                shareReport(activity, EnergyProfiler.getLastReport());
            }
        } else if (position == playerCallsLogRow) {
            setPlayerCallsMode(PlayerCallsDebug.LOG);
        } else if (position == playerCallsBlockRow) {
            setPlayerCallsMode(PlayerCallsDebug.BLOCK);
        } else if (position == playerCallsOffRow) {
            setPlayerCallsMode(PlayerCallsDebug.OFF);
        } else if (position == pluginToggleLogRow) {
            shareReport(activity, PluginToggleTrace.getLog());
        } else if (position == telegramMenuRow) {
            presentFragment(new DebugSettingsActivity());
        }
    }

    private void setPlayerCallsMode(int mode) {
        PlayerCallsDebug.setMode(mode);
        rebuildRows();
    }

    private void showStarted(int text) {
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(text)).show();
    }

    private void shareReport(Activity activity, File file) {
        // a profiler hands over its report some time after it was stopped
        rebuildRows();
        if (!activity.isFinishing() && file != null && file.exists()) {
            ShareUtil.shareFile(activity, file);
        }
    }

    private class ListAdapter extends BaseListAdapter {

        ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    ((HeaderCell) holder.itemView).setText(getString(position == logsHeaderRow
                            ? R.string.OEDebugLogsHeader : R.string.OEDebugToolsHeader));
                    break;
                }
                case TYPE_CHECK: {
                    ((TextCheckCell) holder.itemView).setTextAndCheck(getString(R.string.OEDebugLogs),
                            BuildVars.LOGS_ENABLED, sendLogsRow != -1);
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    final boolean divider = position + 1 != logsDividerRow && position + 1 != toolsDividerRow
                            && position + 1 != bottomDividerRow;
                    if (position == sendLogsRow) {
                        cell.setTextAndIcon(getString(R.string.DebugSendLogs), R.drawable.msg_send, divider);
                    } else if (position == sendLastLogsRow) {
                        cell.setTextAndIcon(getString(R.string.DebugSendLastLogs), R.drawable.msg_send, divider);
                    } else if (position == clearLogsRow) {
                        cell.setTextAndIcon(getString(R.string.DebugClearLogs), R.drawable.msg_clear_solar, divider);
                    } else if (position == jankProfilerRow) {
                        cell.setTextAndIcon(getString(JankProfiler.isRunning()
                                ? R.string.OEProfilerStop : R.string.OEProfilerStart), R.drawable.msg_speed, divider);
                    } else if (position == jankReportRow) {
                        cell.setTextAndIcon(getString(R.string.OEProfilerShareLast), R.drawable.msg_share, divider);
                    } else if (position == energyProfilerRow) {
                        cell.setTextAndIcon(getString(EnergyProfiler.isRunning()
                                ? R.string.OEEnergyProfilerStop : R.string.OEEnergyProfilerStart), R.drawable.msg_speed, divider);
                    } else if (position == energyReportRow) {
                        cell.setTextAndIcon(getString(EnergyProfiler.isRunning()
                                ? R.string.OEEnergyProfilerShareCurrent : R.string.OEEnergyProfilerShareLast), R.drawable.msg_share, divider);
                    } else if (position == playerCallsLogRow) {
                        cell.setTextAndIcon(getString(R.string.OEPlayerCallsLog), R.drawable.msg_log, divider);
                    } else if (position == playerCallsBlockRow) {
                        cell.setTextAndIcon(getString(R.string.OEPlayerCallsBlock), R.drawable.msg_block, divider);
                    } else if (position == playerCallsOffRow) {
                        cell.setTextAndIcon(getString(R.string.OEPlayerCallsOff), R.drawable.msg_cancel, divider);
                    } else if (position == pluginToggleLogRow) {
                        cell.setTextAndIcon(getString(R.string.OEPluginToggleLogShare), R.drawable.msg_share, divider);
                    } else if (position == telegramMenuRow) {
                        cell.setTextAndIcon(getString(R.string.OEDebugTelegramMenu), R.drawable.bug_solar, divider);
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == logsHeaderRow || position == toolsHeaderRow) {
                return TYPE_HEADER;
            } else if (position == logsDividerRow || position == toolsDividerRow || position == bottomDividerRow) {
                return TYPE_SHADOW;
            } else if (position == logsRow) {
                return TYPE_CHECK;
            }
            return TYPE_TEXT;
        }
    }
}
