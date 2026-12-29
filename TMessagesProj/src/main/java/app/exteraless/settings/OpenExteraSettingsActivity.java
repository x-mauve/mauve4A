package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewGroup;


import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.RecyclerListView;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import org.telegram.utils.settings.SharedSettings;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

import app.exteraless.aether.Aether;
import app.exteraless.aether.AetherAccounts;
import app.exteraless.aether.AetherState;
import app.exteraless.aether.ui.AetherActivity;
import app.exteraless.keyring.Keyring;
import app.exteraless.keyring.KeyringSnapshot;
import app.exteraless.keyring.ui.KeyringActivity;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.ui.OrbitActivity;
import app.exteraless.services.ui.ServiceRowCell;
import app.exteraless.updater.GitHubUpdater;
import org.telegram.ui.Components.BulletinFactory;

/**
 * Корневой экран раздела exteraless: About-шапка + категории настроек и ссылки.
 * Открывается из главных настроек (SettingsActivity, id 102).
 */
public class OpenExteraSettingsActivity extends BaseNekoSettingsActivity implements NotificationCenter.NotificationCenterDelegate {

    private static final int MENU_SEARCH = 2;

    private static final int TYPE_ABOUT = 100;
    private static final int TYPE_SERVICE = 101;

    private int aboutRow;

    private int servicesHeaderRow;
    private int orbitRow;
    private int aetherRow;
    private int keyringRow;
    private int servicesDividerRow;

    private int categoriesHeaderRow;
    private int generalRow;
    private int appearanceRow;
    private int privacyRow;
    private int chatsRow;
    private int pluginsRow;
    private int otherRow;
    private int experimentalFeaturesRow;
    private int categoriesDividerRow;

    private int linksHeaderRow;
    private int channelRow;
    private int websiteRow;
    private int linksDividerRow;

    private int developersHeaderRow;
    private int devChannelRow;
    private int labsRow;
    private int docsRow;
    private int sourceRow;
    private int developersDividerRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        aboutRow = addRow("about");

        if (Orbit.isConfigured() || Aether.isConfigured()) {
            servicesHeaderRow = addRow("servicesHeader");
            orbitRow = Orbit.isConfigured() ? addRow("orbit") : -1;
            aetherRow = Aether.isConfigured() ? addRow("aether") : -1;
            keyringRow = Keyring.isAvailable() ? addRow("keyring") : -1;
            servicesDividerRow = addRow();
        } else {
            servicesHeaderRow = orbitRow = aetherRow = keyringRow = servicesDividerRow = -1;
        }

        categoriesHeaderRow = addRow("categoriesHeader");
        generalRow = addRow("general");
        appearanceRow = addRow("appearance");
        privacyRow = addRow("privacy");
        chatsRow = addRow("chats");
        pluginsRow = app.exteraless.plugins.PluginsController.isAvailable() ? addRow("plugins") : -1;
        otherRow = addRow("other");
        // Появляется только с включённым «Allow Experimental Features»: флаг
        // меняется в Other, поэтому строки пересчитываются ещё и в onResume.
        experimentalFeaturesRow = SharedSettings.experimentalSettingsAllowed.get()
                ? addRow("experimentalFeatures") : -1;
        categoriesDividerRow = addRow();

        linksHeaderRow = addRow("linksHeader");
        channelRow = addRow("channel");
        websiteRow = addRow("website");
        linksDividerRow = addRow();

        developersHeaderRow = addRow("developersHeader");
        devChannelRow = addRow("devChannel");
        labsRow = addRow("labs");
        docsRow = addRow("docs");
        sourceRow = addRow("source");
        developersDividerRow = addRow();
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.keyringDidChange);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.orbitStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.aetherStateDidChange);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.keyringDidChange);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        int row = id == NotificationCenter.orbitStateDidChange ? orbitRow
                : id == NotificationCenter.keyringDidChange ? keyringRow : aetherRow;
        if (listAdapter != null && row >= 0) {
            listAdapter.notifyItemChanged(row);
        }
    }

    /**
     * У экстеры корневой экран устроен так: actionBar не занимает места и прозрачен,
     * пока список не прокручен, поэтому логотип стоит выше (в 12.9.0 верх логотипа
     * y=242 при низе actionBar 283). Заголовок проявляется вместе с фоном шапки.
     */
    @Override
    public View createView(Context context) {
        View view = super.createView(context);
        getMessagesController().getContentSettings(null);
        if (actionBar != null && fragmentView instanceof android.widget.FrameLayout) {
            // 1:1 с MainPreferencesActivity.createView из 12.9.0.
            actionBar.setBackground(null);
            actionBar.setCastShadows(false);
            actionBar.setAddToContainer(false);
            if (actionBar.getTitleTextView() != null) {
                actionBar.getTitleTextView().setAlpha(0f);
            }
            ((android.widget.FrameLayout) fragmentView).addView(actionBar,
                    org.telegram.ui.Components.LayoutHelper.createFrame(
                            org.telegram.ui.Components.LayoutHelper.MATCH_PARENT,
                            org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT,
                            android.view.Gravity.TOP));
        }
        if (actionBar != null) {
            final org.telegram.ui.ActionBar.ActionBarMenu menu = actionBar.createMenu();
            menu.addItem(MENU_SEARCH, R.drawable.outline_header_search, getResourceProvider());
            actionBar.setActionBarMenuOnItemClick(new org.telegram.ui.ActionBar.ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == MENU_SEARCH) {
                        showSettingsSearchDialog();
                    }
                }
            });
        }
        return view;
    }

    /**
     * Базовый класс в onInsets обнуляет верхний отступ списка. Нам он нужен: actionBar
     * прозрачный и не занимает места, поэтому без отступа контент уезжает под строку
     * состояния и логотип срезает.
     */
    /**
     * У экстеры на корневом экране адаптивный фон НЕ включается вовсе:
     * {@code BasePreferencesActivity.createView} вызывает {@code setAdaptiveBackground}
     * только при {@code !hasHeaderCell()}, а у {@code MainPreferencesActivity}
     * {@code hasHeaderCell()} возвращает true. Шапка остаётся прозрачной всегда,
     * заголовок не проявляется даже при прокрутке.
     */
    @Override
    protected void setupAdaptiveBackground() {
    }

    /** Блюр-подложка NagramX закрывает верх логотипа; у экстеры её нет. */
    @Override
    protected boolean needActionBarBlur() {
        return false;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (listView != null) {
            listView.setPadding(0, top, 0, bottom);
            listView.setClipToPadding(false);
        }
    }

    /**
     * Строка «Experimental Features» добавляется и убирается тумблером в Other,
     * поэтому после каждого возврата пересчитываем список: notifyDataSetChanged
     * перечитает rowCount и rowMap из updateRows().
     */
    @SuppressLint("NotifyDataSetChanged")
    @Override
    public void onResume() {
        super.onResume();
        updateRows();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OpenExtera);
    }

    @Override
    public int getSearchGuid() {
        return 24000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_settings_old;
    }

    @Override
    public String getSearchPrefix() {
        return "OpenExtera";
    }

    @Override
    protected String getKey() {
        return "exteraless";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == orbitRow) {
            presentFragment(new OrbitActivity());
        } else if (position == aetherRow) {
            presentFragment(new AetherActivity());
        } else if (position == keyringRow) {
            presentFragment(new KeyringActivity());
        } else if (position == generalRow) {
            presentFragment(new OpenExteraGeneralActivity());
        } else if (position == appearanceRow) {
            presentFragment(new OpenExteraAppearanceActivity());
        } else if (position == privacyRow) {
            presentFragment(new OpenExteraPrivacyActivity());
        } else if (position == chatsRow) {
            presentFragment(new OpenExteraChatsActivity());
        } else if (position == pluginsRow) {
            presentFragment(new app.exteraless.plugins.ui.PluginsActivity());
        } else if (position == otherRow) {
            presentFragment(new OpenExteraOtherActivity());
        } else if (position == experimentalFeaturesRow) {
            presentFragment(new OpenExteraExperimentalActivity());
        } else if (position == channelRow) {
            getMessagesController().openByUserName("mauveApp", this, 1);
        } else if (position == devChannelRow) {
            getMessagesController().openByUserName("mauveDev", this, 1);
        } else if (position == websiteRow) {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                    "https://mauve.xchunk.org");
        } else if (position == labsRow) {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                    "https://mauve.xchunk.org/labs");
        } else if (position == docsRow) {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                    "https://mauve.xchunk.org/docs");
        } else if (position == sourceRow) {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                    "https://github.com/x-mauve/mauve4A");
        }
    }

    /**
     * Header pill tap. The state decides what happens; the bulletin needs this
     * fragment as host, which the cell itself does not have.
     */
    private void onUpdateHeaderClicked() {
        int state = GitHubUpdater.getState();
        if (state == GitHubUpdater.STATE_AVAILABLE) {
            GitHubUpdater.Release release = GitHubUpdater.getAvailable();
            if (release != null) {
                GitHubUpdater.download(release, false, null);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.download_arrow,
                        getString(R.string.OEUpdateDownloading),
                        getString(R.string.OEUpdateBackgroundInfo)).show();
            }
        } else if (state == GitHubUpdater.STATE_DOWNLOADING) {
            GitHubUpdater.cancelDownload();
        } else if (state == GitHubUpdater.STATE_READY) {
            GitHubUpdater.installReady(getParentActivity(), getResourceProvider());
        }
    }

    private void bindService(ServiceRowCell cell, boolean orbit) {
        long userId = getUserConfig().getClientUserId();
        boolean connected = orbit ? OrbitConnections.get().isConnected(userId) : AetherAccounts.get().state(userId) == AetherState.CONNECTED;
        cell.bind(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(orbit ? orbitRow : aetherRow,
                orbit ? R.drawable.tabs_orbit_24 : R.drawable.tabs_aether_24,
                getString(orbit ? R.string.OEOrbit : R.string.OEAether),
                getString(orbit ? R.string.OEServicesOrbitInfo : R.string.OEServicesAetherInfo),
                getString(connected ? R.string.OEOrbitConnected : R.string.OEOrbitNotConnected))),
                orbit ? aetherRow >= 0 : keyringRow >= 0);
    }

    private void bindKeyring(ServiceRowCell cell) {
        cell.bind(ServiceRowCell.Factory.roomy(ServiceRowCell.Factory.asLink(keyringRow,
                R.drawable.tabs_keyring_24,
                getString(R.string.OEKeyringName),
                getString(R.string.OEKeyringServiceInfo),
                keyringValue())),
                false);
    }

    private CharSequence keyringValue() {
        KeyringSnapshot snapshot = Keyring.get().snapshot(currentAccount);
        if (snapshot.paused()) {
            return getString(R.string.OEKeyringPaused);
        }
        int phrases = snapshot.current().saved() ? 1 : 0;
        for (KeyringSnapshot.Account account : snapshot.others()) {
            if (account.saved()) {
                phrases++;
            }
        }
        return phrases > 0 ? LocaleController.formatPluralString("OEKeyringPhrases", phrases)
                : getString(R.string.OEKeyringNotSetUp);
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == TYPE_ABOUT) {
                AboutHeaderCell view = new AboutHeaderCell(mContext);
                view.setOnLogoClickListener(v -> {
                    if (GitHubUpdater.isAvailable()) {
                        showDialog(new app.exteraless.updater.UpdaterSheet(OpenExteraSettingsActivity.this));
                    }
                });
                view.setUpdateDelegate(OpenExteraSettingsActivity.this::onUpdateHeaderClicked);
                // У экстеры шапка лежит на фоне окна, а не в карточке-секции.
                view.setTag(RecyclerListView.TAG_NOT_SECTION);
                view.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(view);
            }
            if (viewType == TYPE_SERVICE) {
                return new RecyclerListView.Holder(new ServiceRowCell(mContext, getResourceProvider()));
            }
            return super.onCreateViewHolder(parent, viewType);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == servicesHeaderRow) {
                        cell.setText(getString(R.string.OEMauveServices));
                    } else if (position == categoriesHeaderRow) {
                        cell.setText(getString(R.string.OpenExteraCategories));
                    } else if (position == linksHeaderRow) {
                        cell.setText(getString(R.string.OpenExteraGeneral));
                    } else if (position == developersHeaderRow) {
                        cell.setText(getString(R.string.OpenExteraForDevelopers));
                    }
                    break;
                }
                case TYPE_SERVICE: {
                    if (position == keyringRow) {
                        bindKeyring((ServiceRowCell) holder.itemView);
                    } else {
                        bindService((ServiceRowCell) holder.itemView, position == orbitRow);
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == generalRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraGeneral), R.drawable.msg_media, true);
                    } else if (position == appearanceRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraAppearance), R.drawable.msg_theme, true);
                    } else if (position == privacyRow) {
                        cell.setTextAndIcon(getString(R.string.OEPrivacy), R.drawable.msg_secret, true);
                    } else if (position == chatsRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraChats), R.drawable.msg_discussion, true);
                    } else if (position == pluginsRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraPlugins), R.drawable.msg_plugins, true);
                    } else if (position == otherRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraOther), R.drawable.msg_fave, false);
                    } else if (position == experimentalFeaturesRow) {
                        cell.setTextAndIcon(getString(R.string.OEExperimentalTitle), R.drawable.baseline_code_24, true);
                    } else if (position == channelRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.ProfileChannel),
                                "@mauveApp", R.drawable.msg_channel, true);
                    } else if (position == websiteRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.OpenExteraWebsite),
                                "mauve.xchunk.org", R.drawable.msg_language, false);
                    } else if (position == devChannelRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.OpenExteraDevChannel),
                                "@mauveDev", R.drawable.msg_channel, true);
                    } else if (position == labsRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.OpenExteraLabs),
                                "/labs", R.drawable.msg_labs, true);
                    } else if (position == docsRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.OpenExteraDocumentation),
                                "/docs", R.drawable.msg_log, true);
                    } else if (position == sourceRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.OpenExteraSource),
                                "GitHub", R.drawable.github_logo_white, false);
                    }
                    // ВАЖНО: только после setTextAndIcon* — они сбрасывают imageLeft в 16dp.
                    cell.setImageLeft(21);
                    cell.setOffsetFromImage(71);
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == developersDividerRow) {
                        cell.setText(null);
                        cell.setBackground(Theme.getThemedDrawable(mContext,
                                R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    }
                    break;
                }
            }
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == TYPE_TEXT || holder.getItemViewType() == TYPE_SERVICE;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == aboutRow) {
                return TYPE_ABOUT;
            } else if (position == orbitRow || position == aetherRow || position == keyringRow) {
                return TYPE_SERVICE;
            } else if (position == servicesHeaderRow || position == categoriesHeaderRow
                    || position == linksHeaderRow || position == developersHeaderRow) {
                return TYPE_HEADER;
            } else if (position == servicesDividerRow || position == categoriesDividerRow
                    || position == linksDividerRow) {
                // Промежуток между секциями — тень фиксированной высоты. TextInfoPrivacyCell
                // здесь держал высоту под подпись, которой нет, и оставлял пустое поле.
                return TYPE_SHADOW;
            } else if (position == developersDividerRow) {
                return TYPE_INFO_PRIVACY;
            }
            return TYPE_TEXT;
        }
    }
}
