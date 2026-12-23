# Aether Native 1: Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** mauve can talk to Aether Native v1: signed requests, checked answers, a typed method for every route. Nothing calls it yet.

**Architecture:** A new package `app.exteraless.aether`. `AetherSigner` is pure and tested against the server's frozen vectors. `AetherHttp` signs every request and drops every answer it can't verify, so the layers above see either a trusted answer or "network". `AetherApi` has one method per route and no generic call.

**Tech Stack:** Java 17, OkHttp 5.5 (Okio for Base64 and SHA-256), Gson `JsonObject`, Android Keystore, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Availability and Safety. Contract: `docs/modules/native.md` in the Aether repository (`~/dev/go/aether`, `master`).

**Look:** nothing visible here. The canvas may be attached to the session; this stage doesn't use it.

**Before:** nothing. **Next:** `2026-12-23-aether-native-2a-page.md`. `2026-12-23-aether-native-3-ayugram.md` can go before 2b if production isn't ready.

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays. Commits with tests only leave it alone.
- Comments: American English, short, about why.
- No secret in the repository, the build or CI. The server's address, the bot's name and its public keys aren't secrets. The key pair in `vectors.json` is a published test key.
- Codes, signatures, nonces, device IDs and answers never go to `FileLog`. Log the route's name and the error code only.
- `minSdk` is 24: no `java.util.Base64`; use `okio.ByteString`, which also works in unit tests.
- Nothing in this package imports `app.exteraless.orbit`. Aether and Orbit stay separate.
- No user-visible change in this stage, so no changelog entry.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `test/` is `TMessagesProj/src/test/java/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. **Not `NATIVE_TARGET=SKIP`: it disables the test tasks, and the build still says SUCCESSFUL.** Check that `TMessagesProj/build/test-results/testDebugUnitTest/` has a fresh XML for the class.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The phone's clock is wrong by hours: the first request fails with `clock_skew`, the second one works, and the person notices nothing. (Task 3)
- A hotel Wi-Fi answers with its own page and status 200: it must read as no connection, not as an answer. (Task 3)
- The connection drops after the server handled the request: repeating it with the same nonce would be `replayed`, so a repeat has a new one. (Task 3)
- Android restored the app's data on another phone: the key isn't there. The key store says so instead of crashing. (Task 4)
- The server adds a field or a state this version doesn't know: parsing survives. (Task 5)

---

### Task 1: Build values

**Files:**
- Modify: `TMessagesProj/build.gradle` (after `MAUVE_ORBIT_BOT`, line ~192)
- Create: `java/app/exteraless/aether/AetherConfig.java`
- Test: `test/app/exteraless/aether/AetherConfigTest.java`

**Interfaces:**
- Produces:

```java
final class AetherConfig {
    final String origin;                       // no trailing slash
    final String bot;                          // no "@"
    final Map<String, PublicKey> serverKeys;   // by key id
    /** Null when anything needed is missing, which switches the feature off. */
    static AetherConfig parse(String url, String bot, String keys);
}
```

  - `BuildConfig.AETHER_NATIVE_URL` (default `https://aether.xchunk.org`), `AETHER_BOT` (default `aetherSaverBot`), `AETHER_NATIVE_SERVER_KEYS` (default empty: the owner creates the key for stage 2). Read like `MAUVE_ORBIT_URL`: `local.properties`, then the environment, then the default.
  - The key list is `kid:base64,kid:base64`, base64 of a SubjectPublicKeyInfo. Two entries are how the server's key is rotated.

- [x] **Step 1: Write the failing test.** `SPKI` is `key.public_spki` from the vectors in Task 2.

```java
@Test
public void readsEveryKey() {
    AetherConfig config = AetherConfig.parse("https://aether.test/", "@aetherBot", "a:" + SPKI + ", b:" + SPKI);
    assertEquals("https://aether.test", config.origin);
    assertEquals("aetherBot", config.bot);
    assertEquals(Set.of("a", "b"), config.serverKeys.keySet());
}

@Test
public void isOffWhenSomethingIsMissing() {
    assertNull(AetherConfig.parse("", "aetherBot", "a:" + SPKI));
    assertNull(AetherConfig.parse("https://aether.test", "", "a:" + SPKI));
    assertNull(AetherConfig.parse("https://aether.test", "aetherBot", ""));
}

@Test
public void skipsABrokenKeyAndKeepsTheRest() {
    AetherConfig config = AetherConfig.parse("https://aether.test", "aetherBot", "bad:AAAA,noseparator,a:" + SPKI);
    assertEquals(Set.of("a"), config.serverKeys.keySet());
    assertNull(AetherConfig.parse("https://aether.test", "aetherBot", "bad:AAAA"));
}

@Test
public void refusesAnAddressWithoutEncryption() {
    assertNull(AetherConfig.parse("http://aether.test", "aetherBot", "a:" + SPKI));
}
```

- [x] **Step 2: Run it.** Expected: compilation fails.
- [x] **Step 3: Implement.** The manifest allows cleartext traffic for the whole app, so the `https` check belongs here. Until Task 2 adds the shared parser, parse the key with `KeyFactory.getInstance("EC")` and `X509EncodedKeySpec`.
- [x] **Step 4: Run it.** Expected: PASS.
- [x] **Step 5: Commit** `Add the build values of Aether Native`

---

### Task 2: Signatures

**Files:**
- Create: `java/app/exteraless/aether/AetherSigner.java`, `TMessagesProj/src/test/resources/app/exteraless/aether/vectors.json`
- Modify: `java/app/exteraless/aether/AetherConfig.java` (use `parsePublicKey`)
- Test: `test/app/exteraless/aether/AetherSignerTest.java`

**Interfaces:**
- Produces, all static in the package-private `AetherSigner`:

```java
static String requestString(String method, String path, byte[] body, String time, String nonce, String deviceId);
static String answerString(int status, String path, String nonce, byte[] body);
static String sign(PrivateKey key, String text) throws GeneralSecurityException;   // Base64 of the DER signature
static boolean verify(PublicKey key, String text, String signature);               // false for anything broken
static PublicKey parsePublicKey(String base64) throws GeneralSecurityException;    // P-256 only
static String newNonce();                                                          // 16 random bytes, Base64 URL, no padding
```

- [ ] **Step 1: Copy the vectors** byte for byte from `~/dev/go/aether/internal/native/sign/testdata/vectors.json` (`git -C ~/dev/go/aether show master:internal/native/sign/testdata/vectors.json`). They are frozen: a test that fails means the client is wrong.
- [ ] **Step 2: Write the failing tests**, reading the file with `getResourceAsStream` and Gson:

```java
@Test
public void buildsTheSameStringsAsTheServer() {
    for (JsonObject v : requests) {
        assertEquals(text(v, "signed"), AetherSigner.requestString(text(v, "method"), text(v, "path"),
                bytes(v, "body"), text(v, "time"), text(v, "nonce"), text(v, "key_id")));
    }
    for (JsonObject v : responses) {
        assertEquals(text(v, "signed"), AetherSigner.answerString(v.get("status").getAsInt(),
                text(v, "path"), text(v, "nonce"), bytes(v, "body")));
    }
}

@Test
public void acceptsTheServersSignatures()      // verify(...) is true for all five vectors

@Test
public void refusesAChangedAnswer()            // another body, status, path or nonce: false for each

@Test
public void refusesGarbageInsteadOfASignature() // null, "", "not base64", "AAAA": false, no exception

@Test
public void verifiesItsOwnSignature()          // sign with key.private_pkcs8, verify with key.public_spki

@Test
public void refusesAKeyOnAnotherCurve()        // parsePublicKey throws for a generated secp384r1 key

@Test
public void noncesLookRightAndDiffer()         // 22 characters of [A-Za-z0-9_-], 1000 different ones
```

- [ ] **Step 3: Run them.** Expected: compilation fails.
- [ ] **Step 4: Implement** with `SHA256withECDSA` and `ByteString` (`sha256().hex()`, `base64()`, `decodeBase64`). Okio's `base64Url()` pads: strip the `=`. Text is UTF-8. P-256 means a field size of 256 bits and the order of `secp256r1`.
- [ ] **Step 5: Run them.** Expected: PASS.
- [ ] **Step 6: Commit** `Sign and verify Aether requests`

---

### Task 3: HTTP layer

**Files:**
- Create: `java/app/exteraless/aether/AetherHttp.java`, `test/app/exteraless/aether/FakeAether.java`
- Test: `test/app/exteraless/aether/AetherHttpTest.java`

**Interfaces:**
- Consumes: `AetherConfig`, `AetherSigner`.
- Produces, blocking, never on the UI thread:

```java
final class AetherHttp {
    static final String NETWORK = "network";   // nothing arrived, or it can't be trusted

    /** Who signs. The id is empty while registering. */
    static final class Signer { Signer(String deviceId, PrivateKey key); }

    static final class Answer {
        final int status;                // 0 for NETWORK
        final String code;               // null on success
        final JsonObject data;           // null on failure
        final JsonObject error;          // null on success and for NETWORK
        boolean isSuccessful();
    }

    AetherHttp(AetherConfig config, String userAgent, OkHttpClient client, LongSupplier clockSeconds);

    /** @param path starts with "/", without the version prefix; @param body null for none */
    Answer send(String method, String path, JsonObject body, Signer signer);
}
```

  - `FakeAether`: an OkHttp interceptor like `orbit/FakeServer`, signing its answers with the key of the vectors: `answer(int status, String body)`, `answerUnsigned(int status, String body)`, `answerSignedBy(String kid, int status, String body)`, `fail(IOException)`, `List<Request> requests`, `AetherHttp http(LongSupplier clock)`

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void signsWhatItSends() {
    server.answer(200, "{\"ok\":true,\"data\":{\"device_id\":\"d\",\"state\":\"active\"}}");
    Answer answer = http.send("GET", "/devices/self", null, signer);
    assertTrue(answer.isSuccessful());
    assertEquals("active", answer.data.get("state").getAsString());
    Request request = server.requests.get(0);
    assertEquals("https://aether.test/native/v1/devices/self", request.url().toString());
    assertEquals("d1", request.header("X-Native-Key"));
    assertEquals("1764633600", request.header("X-Native-Time"));
    assertTrue(AetherSigner.verify(publicKey, AetherSigner.requestString("GET", "/native/v1/devices/self",
            new byte[0], "1764633600", request.header("X-Native-Nonce"), "d1"), request.header("X-Native-Signature")));
}

@Test
public void sendsAnEmptyKeyWhileRegistering()        // the header is present and empty

@Test
public void trustsNothingItCannotVerify() {
    server.answerUnsigned(200, OK).answerSignedBy("unknown", 200, OK).answerForAnotherNonce(200, OK)
            .answerUnsigned(403, REVOKED);
    for (int i = 0; i < 4; i++) {
        Answer answer = http.send("GET", "/devices/self", null, signer);
        assertEquals("network", answer.code);
        assertNull(answer.data);
        assertNull(answer.error);
    }
}

@Test
public void readsARefusal()                          // 403 device_state: code, error.state, error.link

@Test
public void correctsTheClockOnceAndRemembers() {
    server.answer(401, "{\"ok\":false,\"error\":{\"code\":\"clock_skew\",\"message\":\"\",\"server_time\":1764640000}}")
            .answer(200, OK).answer(200, OK);
    assertTrue(http.send("GET", "/devices/self", null, signer).isSuccessful());
    assertEquals("1764640000", server.requests.get(1).header("X-Native-Time"));
    assertNotEquals(nonce(0), nonce(1));
    http.send("GET", "/devices/self", null, signer);
    assertEquals("1764640000", server.requests.get(2).header("X-Native-Time"));
}

@Test
public void givesUpWhenTheClockIsStillWrong()        // two clock_skew in a row: two requests, code "clock_skew"

@Test
public void repeatsOnceWithANewNonce()               // fail(new IOException()) then 200: success, nonces differ

@Test
public void doesNotRepeatAfterATimeout()             // fail(new SocketTimeoutException()): one request, "network"

@Test
public void doesNotFollowRedirects()                 // signed 302 to another host: one request, not successful

@Test
public void survivesAnAnswerThatIsNotJson()          // signed "<html>": "network"
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** The client passed in gets `followRedirects(false)` and `retryOnConnectionFailure(false)`: OkHttp would repeat a request with the same nonce, so the layer repeats it itself. Verify the raw body bytes before parsing, and refuse a body over 4 MiB. The clock correction is an offset kept in memory for the life of the object. `Date` is never used: the signature doesn't cover it.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Commit** `Add the HTTP layer of Aether Native`

---

### Task 4: Device key

**Files:**
- Create: `java/app/exteraless/aether/AetherKeys.java`, `java/app/exteraless/aether/AetherKeyStore.java`, `test/app/exteraless/aether/FakeKeys.java`

**Interfaces:**
- Produces:

```java
/** The keys of this phone, one per Telegram account. */
interface AetherKeys {
    /** Replaces the old key. @return Base64 of the public half; null when the phone can't make one */
    String create(long userId);
    /** Null when there is none, for example after a restore on another phone. */
    PrivateKey get(long userId);
    void delete(long userId);
}
final class AetherKeyStore implements AetherKeys { }
```

  - `FakeKeys implements AetherKeys`: in memory, P-256, for tests here and in later stages

- [ ] **Step 1: Implement `AetherKeyStore`.** Alias `mauve_aether_native_<userId>`, `AndroidKeyStore`, EC on `secp256r1`, `PURPOSE_SIGN`, `DIGEST_SHA256`. No user authentication, because the feed signs in the background, and no StrongBox. Every call catches `Exception`, logs it without the alias and returns null. Precedent: `java/app/exteraless/plugins/SignedGrantPreferences.java`.
- [ ] **Step 2: Implement `FakeKeys`** and add one test to `AetherSignerTest`: a key from `FakeKeys.create` parses with `parsePublicKey` and verifies a signature made with `get`.
- [ ] **Step 3: Run it.** Expected: PASS.
- [ ] **Step 4: Check the real store on Waydroid** in Task 6, because unit tests have no Keystore.
- [ ] **Step 5: Commit** `Keep the Aether key of an account in Keystore`

---

### Task 5: API

**Files:**
- Create in `java/app/exteraless/aether/`: `AetherApi.java`, `AetherError.java`, `AetherMessage.java`, `AetherDevice.java`, `AetherOverview.java`, `AetherSettings.java`
- Test: `test/app/exteraless/aether/AetherApiTest.java`

**Interfaces:**
- Consumes: `AetherHttp`.
- Produces, blocking:

```java
final class AetherApi {
    static final class Result<T> { final T value; final AetherError error; boolean isSuccessful(); }

    AetherApi(AetherHttp http);

    Result<Registration> register(Signer signer, String publicKey, String name, String clientVersion, String sessionRef, String language);
    Result<Self> self(Signer signer);
    Result<List<AetherDevice>> devices(Signer signer);
    Result<Boolean> revoke(Signer signer, String deviceId);
    Result<Feed> sync(Signer signer, String cursor);                       // null cursor: no field at all
    Result<Window> deleted(Signer signer, long peer, int minId, int maxId);
    Result<History> history(Signer signer, long peer, int messageId);
    Result<AetherOverview> overview(Signer signer);
    Result<AetherSettings> settings(Signer signer);
    Result<AetherSettings> change(Signer signer, String field, Object value);   // one field per request

    static final class Registration { String deviceId, code, bot, startParam; int codeExpiresIn; }
    static final class Self { String deviceId, state, link; }              // link may be null
    static final class Feed { List<AetherMessage> deleted; String cursor; boolean hasMore; long since; } // since 0 when absent
    static final class Window { List<AetherMessage> messages; int coveredMaxId; boolean truncated; }
    static final class History { List<AetherMessage.Version> versions; int depth; boolean truncated; }
}

final class AetherError {
    enum Kind { NETWORK, BAD_REQUEST, UNKNOWN_DEVICE, BAD_SIGNATURE, DEVICE_STATE, PLAN_REQUIRED, NOT_FOUND, UPDATE_REQUIRED, RATE_LIMITED, SERVER }
    final Kind kind;
    final String state, link, tier;   // null when the error has none
    final int retryAfterSeconds;      // 0 when the error has none
}

public final class AetherMessage {
    long peer, from, date, editDate, deletedAt; int messageId, replyToMessageId; boolean out, hasHistory;
    String text, mediaType /* null for none */, groupedId; List<Entity> entities; Forward forward /* null for none */;
    static final class Entity { String type, language, url, customEmojiId; int offset, length; long userId; }
    static final class Forward { long fromId, date; String fromName; }
    static final class Version { String text, mediaType; List<Entity> entities; long editedAt; boolean current; }
    static AetherMessage parse(JsonObject json);          // null when peer or message_id is missing
    static List<Entity> parseEntities(JsonArray json);    // the cache stores entities as they came
}

final class AetherDevice { String id, name, clientVersion, sessionRef; long createdAt, seenAt; boolean current; }
```

  - `AetherOverview` and `AetherSettings` mirror the contract's fields in camelCase. A setting is `Setting<T> { T value; List<T> options; String lockedTier }`, `options` empty and `lockedTier` null when absent. A limit is `{ String key; long limit; Long used }`, `-1` for no ceiling.

- [ ] **Step 1: Write the failing tests** with `FakeAether`. The bodies are the examples of `docs/modules/native.md`.

```java
@Test
public void registersWithTheContractsFields()   // body has exactly public_key, name, client_version, session_ref, language

@Test
public void asksTheFirstPageWithoutACursor() {
    server.answer(200, "{\"ok\":true,\"data\":{\"events\":[],\"cursor\":\"c1\",\"has_more\":false,\"since\":1764000000}}");
    Feed feed = api.sync(signer, null).value;
    assertEquals("{}", body(0));
    assertEquals("c1", feed.cursor);
    assertEquals(1764000000L, feed.since);
}

@Test
public void readsAMessageWithEverything()       // the example of the contract with a forward, media and entities

@Test
public void readsAMessageWithNothing()          // forward, media null, entities []

@Test
public void skipsEventsItDoesNotKnow()          // type "restored" and a message without a peer: the rest stays

@Test
public void readsAWindowThatWasCut()            // truncated, covered_max_id

@Test
public void mapsEveryRefusal()                  // each code of the contract's table to its Kind, with state, link, tier, retry_after

@Test
public void unknownCodesAreTheServersFault()    // "something_new" with 500: SERVER

@Test
public void readsSettingsWithLocksAndUnknownOptions()  // retention_mode options ["keep","rotate","smart"] all kept

@Test
public void changesOneSetting()                 // change(signer, "retention_in_chat", true): PATCH {"retention_in_chat":true}

@Test
public void aBrokenAnswerIsTheServersFault()    // ok:true without data, a string where a number belongs: SERVER, no exception
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** `unsigned`, `bad_signature`, `replayed` and a repeated `clock_skew` are `BAD_SIGNATURE`. GET and DELETE send no body, POST and PATCH always do. The server refuses unknown fields, so send only the contract's.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Commit** `Add the Aether Native API`

---

### Task 6: Entry point

**Files:**
- Create: `java/app/exteraless/aether/Aether.java`

**Interfaces:**
- Produces:

```java
public final class Aether {
    public static boolean isConfigured();        // the build has an address, a bot and a key
    static AetherConfig config();                // null when not configured
    static AetherApi api();
    static AetherKeys keys();
    static void execute(Runnable task);          // blocking work, up to 3 threads, none left when idle
}
```

- [ ] **Step 1: Implement** after `Orbit.http()` and `Orbit.execute`: timeouts 10 s to connect, 20 s to read and write, 30 s for a call; the same User-Agent format; thread name `aether`.
- [ ] **Step 2: Check on Waydroid with a temporary call, not committed.** In `LaunchActivity.onCreate`: create a key for a test user ID, call `self` with it and a made-up device ID, log the error's kind, delete the key. Build with `AETHER_NATIVE_SERVER_KEYS` set to any valid entry in `local.properties`. Expected while production has no Native: `NETWORK`, because nginx answers without a signature. With Native on and the real key: `UNKNOWN_DEVICE`, which proves the whole path. Remove the call and check that `git diff` is empty.
- [ ] **Step 3: Run every test of the package:** `--tests 'app.exteraless.aether.*'`. Expected: PASS, five classes in the results folder.
- [ ] **Step 4: Build and install** `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`. Expected: mauve starts and looks as before.
- [ ] **Step 5: Commit** `Add the entry point of Aether Native`
