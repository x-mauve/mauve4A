package app.exteraless.aether;

/** Revokes devices of an account, with the key that it had when the pass began. */
final class AetherRevocationServer implements AetherRevocations.Server {

    private final AetherAccounts accounts;
    private final AetherApi api;
    private final long userId;
    private final AetherHttp.Signer signer;

    private AetherRevocationServer(AetherAccounts accounts, AetherApi api, long userId, AetherHttp.Signer signer) {
        this.accounts = accounts;
        this.api = api;
        this.userId = userId;
        this.signer = signer;
    }

    /** Null when the server would refuse the account. */
    static AetherRevocationServer of(AetherAccounts accounts, AetherApi api, long userId) {
        AetherState state = accounts.state(userId);
        AetherHttp.Signer signer = state == AetherState.CONNECTED || state == AetherState.DEVICE_LIMIT ? accounts.signer(userId) : null;
        return signer != null ? new AetherRevocationServer(accounts, api, userId, signer) : null;
    }

    @Override
    public boolean isThisPhone(String deviceId) {
        // It may have connected again since the pass began
        return deviceId.equals(signer.deviceId) || deviceId.equals(accounts.deviceId(userId));
    }

    @Override
    public AetherApi.Result<AetherDevices> devices() {
        return report(api.devices(signer));
    }

    @Override
    public AetherApi.Result<Boolean> revoke(String deviceId) {
        return report(api.revoke(signer, deviceId));
    }

    private <T> AetherApi.Result<T> report(AetherApi.Result<T> result) {
        // The account loses its key when signing fails twice. Passes nobody sees may follow each other within
        // moments, so for them Keystore that is busy for a second would be enough
        if (result.isSuccessful() || result.error.kind != AetherError.Kind.KEY && result.error.kind != AetherError.Kind.BAD_SIGNATURE) {
            accounts.report(userId, signer.deviceId, result.error);
        }
        return result;
    }
}
