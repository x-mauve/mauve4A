package app.exteraless.keyring;

/** What became of a master password. {@code waitMillis}: how long there is no next try, with WAIT only. */
public record KeyringPasswordResult(Kind kind, long waitMillis) {

    public enum Kind {
        DONE,
        WRONG,
        /** Too many wrong ones. This password wasn't even looked at. */
        WAIT,
        /** Something else went wrong. Nobody knows whether the password is right. */
        FAILED
    }

    static KeyringPasswordResult of(Kind kind) {
        return new KeyringPasswordResult(kind, 0);
    }
}
