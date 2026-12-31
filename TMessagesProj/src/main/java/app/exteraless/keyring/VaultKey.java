package app.exteraless.keyring;

import java.security.SecureRandom;
import java.util.Arrays;

/** 32 random bytes that encrypt every phrase. */
final class VaultKey implements AutoCloseable {

    private static final int LENGTH = 32;

    private byte[] bytes;

    private VaultKey(byte[] bytes) {
        this.bytes = bytes;
    }

    static VaultKey random(SecureRandom random) {
        byte[] bytes = new byte[LENGTH];
        random.nextBytes(bytes);
        return new VaultKey(bytes);
    }

    /** Takes the array. */
    static VaultKey of(byte[] bytes) {
        if (bytes.length != LENGTH) {
            throw new IllegalArgumentException("wrong length");
        }
        return new VaultKey(bytes);
    }

    /** The array itself, not a copy. */
    byte[] bytes() {
        if (bytes == null) {
            throw new IllegalStateException("closed");
        }
        return bytes;
    }

    VaultKey copy() {
        return new VaultKey(bytes().clone());
    }

    @Override
    public void close() {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
            bytes = null;
        }
    }
}
