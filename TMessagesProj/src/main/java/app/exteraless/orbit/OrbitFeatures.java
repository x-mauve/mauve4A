package app.exteraless.orbit;

/**
 * IDs of the features that Orbit can switch off without a release.
 *
 * The registry lives in docs/api-v1.md of the Orbit repository: IDs never change
 * meaning, and a new one is added there in the same release that adds the check.
 */
public final class OrbitFeatures {

    public static final String BADGES = "orbit.badges";
    public static final String CLIENT_MARK = "orbit.client_mark";
    public static final String BACKUP = "orbit.backup";
    public static final String AI = "ai";
    public static final String AI_TELEGRAM_REPLACEMENT = "ai.telegram_replacement";
    public static final String LINKS_CLEANER = "links.cleaner";
    public static final String MATH_INLINE = "math.inline";
    public static final String MATH_CURRENCY = "math.currency";
    public static final String PILLSTACK = "pillstack";
    public static final String PILLSTACK_EXCHANGE_RATES = "pillstack.exchange_rates";
    public static final String PLAYER = "player";
    public static final String PLAYER_ONLINE_LYRICS = "player.online_lyrics";
    public static final String PLUGINS = "plugins";
    public static final String PROXY_PING = "proxy.ping";
    public static final String SPEECH_VOSK = "speech.vosk";
    public static final String SPEECH_SYSTEM_STT = "speech.system_stt";
    public static final String CAMERA_CAMERAX = "camera.camerax";
    public static final String UPDATER = "updater";
    public static final String APP_ICONS = "app_icons";
    public static final String ICON_PACKS = "icon_packs";
    public static final String BACKUP_LOCAL = "backup.local";
    public static final String BACKUP_AYU_IMPORT = "backup.ayu_import";
    public static final String CHATS_CROSS_ACCOUNT_FORWARD = "chats.cross_account_forward";
    public static final String CHATS_TRANSLATE_BEFORE_SEND = "chats.translate_before_send";
    public static final String CHATS_USER_LOOKUP = "chats.user_lookup";
    public static final String FEED = "feed";
    public static final String GLYPH = "glyph";
    public static final String PRIVACY_BOT_ACCOUNTS = "privacy.bot_accounts";
    public static final String CRASH_REPORTS = "crash.reports";
    public static final String GHOST_OWN_LAST_SEEN = "ghost.own_last_seen";
    public static final String HOLIDAYS = "holidays";
    public static final String NOWPLAYING = "nowplaying";

    private OrbitFeatures() {
    }

    /** Cheap enough for drawing code. A feature is on unless the last config says otherwise. */
    public static boolean isEnabled(String id) {
        OrbitConfig config = Orbit.config();
        return config == null || !config.isFeatureOff(id);
    }
}
