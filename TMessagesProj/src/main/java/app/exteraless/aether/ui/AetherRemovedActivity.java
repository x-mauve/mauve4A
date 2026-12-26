package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

import app.exteraless.aether.AetherRemovedChats;
import app.exteraless.aether.AetherRemovedList;
import app.exteraless.aether.AetherRemovedLoader;
import app.exteraless.services.ui.ServiceListActivity;
import app.exteraless.services.ui.ServiceRowCell;
import tw.nekomimi.nekogram.utils.ShareUtil;

/** What was removed from mauve on this phone, by chat. Works without a connection, like the removing itself. */
public class AetherRemovedActivity extends ServiceListActivity {

    private static final int ITEM_EXPORT = 1;
    private static final int ITEM_IMPORT = 2;
    private static final int CHAT_ID_BIT = 1 << 29;

    private static final int REQUEST_FILE = 1;

    private AetherRemovedLoader loader;
    private AetherRemovedCardView cardView;
    private AetherRemovedEmptyView emptyView;
    private TextView noteView;

    @Override
    public boolean onFragmentCreate() {
        loader = new AetherRemovedLoader(currentAccount, this::update);
        loader.start(getNotificationCenter());
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        loader.stop(getNotificationCenter());
        super.onFragmentDestroy();
    }

    @Override
    public void onResume() {
        super.onResume();
        loader.load();
    }

    @Override
    protected CharSequence title() {
        return getString(R.string.OEAetherRemoved);
    }

    @Override
    protected void createViews(Context context) {
        cardView = new AetherRemovedCardView(context, getResourceProvider(), this::askAndRestoreAll);
        emptyView = new AetherRemovedEmptyView(context, getResourceProvider());
        noteView = AetherNote.create(context, getResourceProvider());
        noteView.setPadding(dp(24), dp(10), dp(24), dp(12));
        noteView.setText(getString(R.string.OEAetherRemovedNote));
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        // As on the Aether page: the Segments divider style needs it
        listView.setLegacySections(true);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        AetherRemovedList list = loader.list();
        if (list == null) {
            return;
        }
        boolean empty = list.chats.isEmpty();
        if (!list.isCounted) {
            // Nothing true can be said about the messages, but the list itself can still be moved
            items.add(UItem.asHeader(getString(R.string.OEAetherMove)));
        } else if (empty) {
            items.add(UItem.asCustomShadow(emptyView, LayoutHelper.WRAP_CONTENT));
        } else {
            cardView.bind(list.total);
            items.add(UItem.asCustom(cardView, LayoutHelper.WRAP_CONTENT));
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.OEAetherRemovedChats)));
            for (AetherRemovedChats.Chat chat : list.chats) {
                items.add(chatRow(chat));
            }
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.OEAetherMove)));
        }
        if (list.hasRecords) {
            items.add(row(ITEM_EXPORT, R.drawable.aether_export_24, R.string.OEAetherExport, R.string.OEAetherExportInfo));
        }
        items.add(row(ITEM_IMPORT, R.drawable.aether_import_24, R.string.OEAetherImport, R.string.OEAetherImportInfo));
        if (!empty) {
            items.add(UItem.asCustomShadow(noteView, LayoutHelper.WRAP_CONTENT));
        }
    }

    private UItem chatRow(AetherRemovedChats.Chat chat) {
        TLRPC.User user = getMessagesController().getUser(chat.peer);
        String count = formatPluralString("OEAetherRemovedCount", chat.count, AetherText.number(chat.count));
        return ServiceRowCell.Factory.withAvatar(ServiceRowCell.Factory.asButton(CHAT_ID_BIT | Long.hashCode(chat.peer) & CHAT_ID_BIT - 1, 0,
                UserObject.getUserName(user), count, getString(R.string.OEAetherRestore), false), chat.peer, user);
    }

    private static UItem row(int id, int icon, int title, int info) {
        return ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(id, icon, getString(title), getString(info), null));
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        long peer = ServiceRowCell.Factory.userId(item);
        if (peer != 0) {
            if (((ServiceRowCell) view).isOnButton(x)) {
                AetherRemovedList.restore(currentAccount, peer);
                loader.load();
            }
        } else if (item.id == ITEM_EXPORT) {
            export();
        } else if (item.id == ITEM_IMPORT) {
            pickFile();
        }
    }

    private void askAndRestoreAll() {
        if (getParentActivity() == null) {
            return;
        }
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.OEAetherRestoreAllTitle))
                .setMessage(getString(R.string.OEAetherRestoreAllText))
                .setPositiveButton(getString(R.string.OEAetherRestore), (dialog, which) -> {
                    AetherRemovedList.restoreAll(currentAccount);
                    loader.load();
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    private void export() {
        AetherRemovedList.exportFile(currentAccount, file -> {
            Activity activity = getParentActivity();
            if (activity == null || isPaused()) {
                return;
            }
            if (file != null) {
                ShareUtil.shareFile(activity, file);
            } else {
                showError(R.string.ErrorOccurred);
            }
        });
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // Not every app knows the type of a JSON file
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_FILE);
        } catch (RuntimeException e) {
            FileLog.e("aether: no file picker: " + e.getClass().getSimpleName());
            showError(R.string.ErrorOccurred);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_FILE || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        AetherRemovedList.importFile(currentAccount, data.getData(), imported -> {
            loader.load();
            if (fragmentView != null) {
                show(imported);
            }
        });
    }

    private void show(AetherRemovedList.Imported imported) {
        switch (imported.kind) {
            case MERGED:
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, formatPluralString("OEAetherImported", imported.changes)).show();
                break;
            case NOTHING_NEW:
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, getString(R.string.OEAetherImportedNothing)).show();
                break;
            case NOT_A_LIST:
                showError(R.string.OEAetherImportNotAList);
                break;
            case ANOTHER_ACCOUNT:
                showError(R.string.OEAetherImportAnotherAccount);
                break;
            case NEWER:
                showError(R.string.OEAetherImportNewer);
                break;
            default:
                showError(R.string.ErrorOccurred);
        }
    }

    private void showError(int text) {
        BulletinFactory.of(this).createErrorBulletin(getString(text)).show();
    }
}
