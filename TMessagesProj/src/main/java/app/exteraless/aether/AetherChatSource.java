package app.exteraless.aether;

/** Asks the server about a chat, with the key that the account had when the loading began. */
final class AetherChatSource implements AetherChatWindow.Source {

    private final AetherAccounts accounts;
    private final AetherApi api;
    private final long userId;
    private final AetherHttp.Signer signer;

    private AetherChatSource(AetherAccounts accounts, AetherApi api, long userId, AetherHttp.Signer signer) {
        this.accounts = accounts;
        this.api = api;
        this.userId = userId;
        this.signer = signer;
    }

    /** Null when the account isn't connected. */
    static AetherChatSource of(AetherAccounts accounts, AetherApi api, long userId) {
        AetherHttp.Signer signer = accounts.isActive(userId) ? accounts.signer(userId) : null;
        return signer != null ? new AetherChatSource(accounts, api, userId, signer) : null;
    }

    @Override
    public AetherApi.Result<AetherApi.Window> ask(long peer, int minId, int maxId) {
        AetherApi.Result<AetherApi.Window> result = api.deleted(signer, peer, minId, maxId);
        accounts.report(userId, signer.deviceId, result.error);
        // The cache can't know that the account has logged out meanwhile
        return result.isSuccessful() && !signer.deviceId.equals(accounts.deviceId(userId))
                ? AetherApi.Result.failure(AetherError.broken()) : result;
    }
}
