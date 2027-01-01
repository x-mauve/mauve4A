package app.exteraless.keyring;

import com.google.gson.JsonObject;

import java.security.GeneralSecurityException;

/** A key that never leaves the phone and asks for nothing. */
interface PhoneKey {

    /** Returns the alias of a new key. */
    String create() throws GeneralSecurityException;

    /** The result has "n" and "d", as {@link Sealed} does. */
    JsonObject wrap(String alias, byte[] data) throws GeneralSecurityException;

    byte[] unwrap(String alias, JsonObject wrapped) throws GeneralSecurityException;

    void delete(String alias);
}
