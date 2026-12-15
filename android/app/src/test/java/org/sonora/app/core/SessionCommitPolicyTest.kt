package org.sonora.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.LibraryShape
import org.sonora.app.core.model.ProviderProfile
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.SessionSnapshot

/** Pins how Android proves that a native session mutation reached its commit point. */
class SessionCommitPolicyTest {
    @Test
    fun `an exact expectation includes the provider account profile and auth state`() {
        val session = session(profile = "profile-a", authenticated = true)

        assertTrue(SessionExpectation.exact(session).matches(session))
    }

    @Test
    fun `an exact expectation rejects another profile`() {
        val session = session(profile = "profile-a", authenticated = true)
        val expectation = SessionExpectation.exact(session)

        assertFalse(expectation.matches(session(profile = "profile-b", authenticated = true)))
    }

    @Test
    fun `a guest expectation rejects an authenticated session`() {
        val expectation = SessionExpectation(authenticated = false)

        assertTrue(expectation.matches(session(profile = "guest", authenticated = false)))
        assertFalse(expectation.matches(session(profile = "profile-a", authenticated = true)))
    }

    @Test
    fun `an unreadable reconciled session makes a reported failure uncertain`() {
        val outcome = failedSessionCommit(
            error = SonoraCoreException("native sign-out failed"),
            reconciliation = SessionReconciliationFailure.UNAVAILABLE,
        )

        assertTrue(outcome.uncertain)
    }

    @Test
    fun `an observable different session makes a reported failure stable`() {
        val outcome = failedSessionCommit(
            error = SonoraCoreException("native sign-out failed"),
            reconciliation = SessionReconciliationFailure.DIFFERENT,
        )

        assertFalse(outcome.uncertain)
    }

    @Test
    fun `a reported native sign-out failure retains the durable tombstone`() {
        val policy = signOutPolicy(
            SessionCommitOutcome.Failed(
                error = SonoraCoreException("native sign-out failed"),
                uncertain = false,
            ),
        )

        assertTrue(policy.retainTombstoneAfterFailure)
        assertTrue(policy.retryNativeSignOut)
        assertTrue(policy.publishGuestSession)
    }

    @Test
    fun `an unobservable native sign-out retains the durable tombstone`() {
        val policy = signOutPolicy(
            SessionCommitOutcome.Failed(
                error = SonoraCoreException("native sign-out was not observable"),
                uncertain = true,
            ),
        )

        assertTrue(policy.retainTombstoneAfterFailure)
        assertTrue(policy.retryNativeSignOut)
        assertTrue(policy.publishGuestSession)
    }

    @Test
    fun `a confirmed native sign-out does not request another native attempt`() {
        val policy = signOutPolicy(
            SessionCommitOutcome.Committed(session(profile = "guest", authenticated = false)),
        )

        assertFalse(policy.retainTombstoneAfterFailure)
        assertFalse(policy.retryNativeSignOut)
        assertTrue(policy.publishGuestSession)
    }

    private fun session(profile: String, authenticated: Boolean): SessionSnapshot = SessionSnapshot(
        scope = ProviderScope(
            provider = "youtube",
            account = if (authenticated) "youtube" else "youtube-guest",
            profile = profile,
        ),
        profile = ProviderProfile(id = profile, displayName = "Listener"),
        authenticated = authenticated,
        shape = LibraryShape.SAVED,
        capabilitiesVersion = 1,
        providerCapabilities = emptyList(),
    )
}
