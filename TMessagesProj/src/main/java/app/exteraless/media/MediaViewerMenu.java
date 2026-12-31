package app.exteraless.media;

import org.telegram.messenger.R;

import tw.nekomimi.nekogram.config.ConfigItem;
import xyz.nextalone.nagram.NaConfig;

/** The actions of the media viewer menu and which of them go under Other. */
public final class MediaViewerMenu {

    public enum Action {
        SHOW_IN_CHAT(R.string.ShowInChat, R.drawable.msg_message, NaConfig.INSTANCE.getMediaViewerMenuItemShowInChat()),
        REPLY(R.string.Reply, R.drawable.menu_reply, NaConfig.INSTANCE.getMediaViewerMenuItemReply()),
        FORWARD(R.string.Forward, R.drawable.msg_forward, NaConfig.INSTANCE.getMediaViewerMenuItemForward()),
        SHARE(R.string.ShareFile, R.drawable.msg_shareout, NaConfig.INSTANCE.getMediaViewerMenuItemShare()),
        DELETE(R.string.Delete, R.drawable.msg_delete, NaConfig.INSTANCE.getMediaViewerMenuItemDelete()),
        OPEN_IN(R.string.OpenInExternalApp, R.drawable.msg_openin, NaConfig.INSTANCE.getMediaViewerMenuItemOpenIn()),
        EDIT(R.string.EditPhoto, R.drawable.msg_header_draw, NaConfig.INSTANCE.getMediaViewerMenuItemEdit()),
        PIP(R.string.PipMinimize, R.drawable.menu_video_pip, NaConfig.INSTANCE.getMediaViewerMenuItemPip()),
        LIVE_CAPTIONS(R.string.VideoPlayerLiveCaptions, R.drawable.msg_language, NaConfig.INSTANCE.getMediaViewerMenuItemLiveCaptions()),
        SHOW_ALL(R.string.ShowAllMedia, R.drawable.msg_media, NaConfig.INSTANCE.getMediaViewerMenuItemShowAll()),
        ADD_TO_GIFS(R.string.SaveToGIFs, R.drawable.msg_gif, NaConfig.INSTANCE.getMediaViewerMenuItemAddToGifs()),
        CREATE_STICKER(R.string.CreateSticker, R.drawable.msg_sticker, NaConfig.INSTANCE.getMediaViewerMenuItemCreateSticker()),
        NO_QUOTE_FORWARD(R.string.NoQuoteForward, R.drawable.msg_forward_noquote, NaConfig.INSTANCE.getMediaViewerMenuItemNoQuoteForward()),
        COPY_PHOTO(R.string.CopyPhoto, R.drawable.msg_copy_photo, NaConfig.INSTANCE.getMediaViewerMenuItemCopyPhoto()),
        COPY_FRAME(R.string.CopyVideoFrame, R.drawable.msg_copy_photo, NaConfig.INSTANCE.getMediaViewerMenuItemCopyFrame()),
        SCAN_QR(R.string.ScanQRCode, R.drawable.msg_qrcode, NaConfig.INSTANCE.getMediaViewerMenuItemScanQRCode()),
        STICKERS(R.string.ShowStickers, R.drawable.msg_sticker, NaConfig.INSTANCE.getMediaViewerMenuItemStickers()),
        SET_PROFILE_PHOTO(R.string.SetProfilePhoto, R.drawable.msg_openprofile, NaConfig.INSTANCE.getMediaViewerMenuItemSetProfilePhoto()),
        SET_AS_MAIN(R.string.SetAsMain, R.drawable.msg_openprofile, NaConfig.INSTANCE.getMediaViewerMenuItemSetAsMain()),
        REPORT(R.string.ReportProfilePhoto, R.drawable.msg_report, NaConfig.INSTANCE.getMediaViewerMenuItemReport()),
        TRANSLATE(R.string.TranslateMessage, R.drawable.msg_translate, NaConfig.INSTANCE.getMediaViewerMenuItemTranslate());

        public final int title;
        public final int icon;
        /** True keeps the action in the main list. */
        public final ConfigItem config;

        Action(int title, int icon, ConfigItem config) {
            this.title = title;
            this.icon = icon;
            this.config = config;
        }
    }

    /**
     * Returns which actions go under Other. A lone visible one stays in the main list:
     * a panel holding one row costs a tap and saves nothing.
     */
    public static boolean[] overflow(boolean[] visible, boolean[] main) {
        boolean[] result = new boolean[main.length];
        int count = 0;
        for (int i = 0; i < main.length; i++) {
            result[i] = !main[i];
            if (result[i] && visible[i]) {
                count++;
            }
        }
        if (count == 1) {
            for (int i = 0; i < main.length; i++) {
                if (visible[i]) {
                    result[i] = false;
                }
            }
        }
        return result;
    }
}
