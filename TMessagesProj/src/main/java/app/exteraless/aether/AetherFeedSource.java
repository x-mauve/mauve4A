package app.exteraless.aether;

/** Reads the feed with the key that the account had when the pass began. */
final class AetherFeedSource implements AetherSync.Source {

    final String deviceId;
    private final AetherAccounts accounts;
    private final AetherApi api;
    private final long userId;
    private final AetherHttp.Signer signer;

    private AetherFeedSource(AetherAccounts accounts, AetherApi api, long userId, AetherHttp.Signer signer) {
        this.accounts = accounts;
        this.api = api;
        this.userId = userId;
        this.signer = signer;
        this.deviceId = signer.deviceId;
    }

    /** Null when the account isn't connected. */
    static AetherFeedSource of(AetherAccounts accounts, AetherApi api, long userId) {
        AetherHttp.Signer signer = accounts.isActive(userId) ? accounts.signer(userId) : null;
        return signer != null ? new AetherFeedSource(accounts, api, userId, signer) : null;
    }

    @Override
    public AetherApi.Result<AetherApi.Feed> page(String cursor) {
        AetherApi.Result<AetherApi.Feed> result = api.sync(signer, cursor);
        accounts.report(userId, deviceId, result.error);
        // The cache can't know that the account has logged out meanwhile
        return result.isSuccessful() && !deviceId.equals(accounts.deviceId(userId))
                ? AetherApi.Result.failure(AetherError.broken()) : result;
    }
}
