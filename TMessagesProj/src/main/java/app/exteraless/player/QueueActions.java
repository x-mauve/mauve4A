package app.exteraless.player;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;

import java.util.Collections;
import java.util.List;

/** "Play next" and "Add to queue", shared by the menus that offer them. */
public final class QueueActions {

    private QueueActions() {
    }

    public static boolean canQueue(List<MessageObject> tracks) {
        for (MessageObject track : tracks) {
            if (!MediaController.getInstance().canQueue(track)) {
                return false;
            }
        }
        return !tracks.isEmpty();
    }

    public static void playNext(List<MessageObject> tracks, BulletinFactory bulletins) {
        // Music may have stopped while the menu was open
        if (!canQueue(tracks)) {
            return;
        }
        MediaController.getInstance().playNext(tracks);
        bulletins.createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.OEPlayerPlayNextDone)).show();
    }

    public static void addToQueue(List<MessageObject> tracks, BulletinFactory bulletins) {
        if (!canQueue(tracks)) {
            return;
        }
        MediaController.getInstance().addToQueue(tracks);
        bulletins.createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.OEPlayerAddToQueueDone)).show();
    }

    public static void addOptions(ItemOptions options, MessageObject track, BulletinFactory bulletins) {
        addOptions(options, Collections.singletonList(track), bulletins, null);
    }

    public static void addOptions(ItemOptions options, List<MessageObject> tracks, BulletinFactory bulletins, Runnable onDone) {
        if (!canQueue(tracks)) {
            return;
        }
        options.add(R.drawable.baseline_playlist_play_24, LocaleController.getString(R.string.OEPlayerPlayNext), () -> {
            options.dismiss();
            playNext(tracks, bulletins);
            if (onDone != null) {
                onDone.run();
            }
        });
        options.add(R.drawable.baseline_playlist_add_24, LocaleController.getString(R.string.OEPlayerAddToQueue), () -> {
            options.dismiss();
            addToQueue(tracks, bulletins);
            if (onDone != null) {
                onDone.run();
            }
        });
    }
}
