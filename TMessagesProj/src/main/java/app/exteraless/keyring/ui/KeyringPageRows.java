package app.exteraless.keyring.ui;

import app.exteraless.keyring.KeyringSnapshot;
import app.exteraless.keyring.KeyringWarning;

/** Which parts of the page a snapshot needs. */
record KeyringPageRows(Hero hero, Buttons buttons, boolean modes, boolean modesEnabled, boolean rejectedNote,
                       boolean pitch, boolean others, boolean confirmation, boolean pause, boolean history,
                       KeyringWarning warning, boolean secondKey, boolean thirdKey) {

    enum Hero { SAVED, PAUSED, NO_PHRASE, REJECTED, EMPTY, PROTECT_FIRST }

    enum Buttons { SHOW_AND_REPLACE, SHOW_AND_NEW, ADD, ADD_OFF }

    static KeyringPageRows of(KeyringSnapshot snapshot) {
        boolean saved = snapshot.current().saved();
        boolean hasPhrases = snapshot.hasPhrases();
        KeyringWarning warning = snapshot.warning();

        Hero hero;
        Buttons buttons;
        if (saved) {
            boolean rejected = !snapshot.paused() && snapshot.current().rejectedAt() > 0;
            hero = snapshot.paused() ? Hero.PAUSED : rejected ? Hero.REJECTED : Hero.SAVED;
            buttons = rejected ? Buttons.SHOW_AND_NEW : Buttons.SHOW_AND_REPLACE;
        } else if (warning == KeyringWarning.NO_SCREEN_LOCK || warning == KeyringWarning.LOCK_REMOVED) {
            hero = Hero.PROTECT_FIRST;
            buttons = Buttons.ADD_OFF;
        } else {
            hero = hasPhrases ? Hero.NO_PHRASE : Hero.EMPTY;
            buttons = Buttons.ADD;
        }

        boolean secondKey = false;
        boolean thirdKey = false;
        for (KeyringSnapshot.Account other : snapshot.others()) {
            secondKey |= other.saved();
            // Without any phrase the dashed key of the current account hangs alone
            thirdKey |= hasPhrases && !other.saved();
        }

        boolean modes = hero == Hero.SAVED || hero == Hero.PAUSED;
        return new KeyringPageRows(hero, buttons, modes, hero == Hero.SAVED, hero == Hero.REJECTED,
                hero == Hero.EMPTY, !snapshot.others().isEmpty(), hasPhrases,
                hero != Hero.EMPTY && hero != Hero.PROTECT_FIRST, hero != Hero.EMPTY,
                warning, secondKey, thirdKey);
    }
}
