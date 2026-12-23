package app.exteraless.aether;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import okhttp3.HttpUrl;
import okio.ByteString;

/** Where Aether is and whose answers to trust. Set at build time. */
final class AetherConfig {

    /** Without a trailing slash. */
    final String origin;
    /** Without "@". */
    final String bot;
    /** By key ID. Two at once are how the server's key is rotated. */
    final Map<String, PublicKey> serverKeys;

    private AetherConfig(String origin, String bot, Map<String, PublicKey> serverKeys) {
        this.origin = origin;
        this.bot = bot;
        this.serverKeys = Collections.unmodifiableMap(serverKeys);
    }

    /**
     * Null when anything needed is missing, which switches the feature off.
     *
     * @param keys {@code kid:base64,kid:base64}, each a SubjectPublicKeyInfo
     */
    static AetherConfig parse(String url, String bot, String keys) {
        HttpUrl address = HttpUrl.parse(url.trim());
        // The manifest allows cleartext traffic for the whole app, so nothing else would stop it.
        // The path is part of the signature, so the address can't have one of its own.
        if (address == null || !address.isHttps() || !"/".equals(address.encodedPath()) || address.query() != null) {
            return null;
        }
        String botName = bot.trim();
        if (botName.startsWith("@")) {
            botName = botName.substring(1);
        }
        Map<String, PublicKey> serverKeys = parseKeys(keys);
        if (botName.isEmpty() || serverKeys.isEmpty()) {
            return null;
        }
        String origin = address.toString();
        return new AetherConfig(origin.substring(0, origin.length() - 1), botName, serverKeys);
    }

    private static Map<String, PublicKey> parseKeys(String keys) {
        Map<String, PublicKey> result = new HashMap<>();
        for (String entry : keys.split(",")) {
            int separator = entry.indexOf(':');
            if (separator < 0) {
                continue;
            }
            try {
                result.put(entry.substring(0, separator).trim(), parsePublicKey(entry.substring(separator + 1).trim()));
            } catch (GeneralSecurityException ignored) {
                // One broken entry must not take the working key with it
            }
        }
        return result;
    }

    private static PublicKey parsePublicKey(String base64) throws GeneralSecurityException {
        ByteString bytes = ByteString.decodeBase64(base64);
        if (bytes == null) {
            throw new GeneralSecurityException("not Base64");
        }
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(bytes.toByteArray()));
    }
}
