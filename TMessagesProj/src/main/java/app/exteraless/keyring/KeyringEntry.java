package app.exteraless.keyring;

/** One attempt to enter a phrase, without the phrase. */
public record KeyringEntry(long id, long userId, long time, Way way, Result result) {

    public enum Way { AUTOMATIC, ASKED, PILL }

    public enum Result { ENTERED, DECLINED, REJECTED, SILENT }
}
