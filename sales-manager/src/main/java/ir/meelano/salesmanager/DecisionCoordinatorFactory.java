package ir.meelano.salesmanager;

import android.content.Context;

/** Binds both the endpoint check and JDBC connection to the very same immutable profile. */
final class DecisionCoordinatorFactory {
    private DecisionCoordinatorFactory() { }
    static DecisionRecoveryCoordinator create(Context context, SqlConnectionConfig.Profile profile) {
        if (context == null || profile == null || !profile.complete()) throw new IllegalArgumentException("Missing SQL profile");
        ManagerDecisionRepository repository = new ManagerDecisionRepository(() -> SqlConnectionConfig.connect(profile, null));
        DecisionRecoveryCoordinator.Gateway gateway = new DecisionRecoveryCoordinator.Gateway() {
            @Override public void submit(PendingDecision p) throws Exception {
                repository.submitPending(p, profile.host, profile.port, profile.database, profile.user);
            }
            @Override public ManagerDecisionRepository.RequestStatus check(PendingDecision p) throws Exception {
                return repository.checkPending(p, profile.host, profile.port, profile.database, profile.user);
            }
        };
        return new DecisionRecoveryCoordinator(new PendingDecisionStore(context), gateway,
                profile.host, profile.port, profile.database, profile.user);
    }
}
