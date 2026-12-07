package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.datastore.SessionDataStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * In-memory OkHttp request tag used to enforce a single retry per original request
 * without leaking internal retry headers onto the wire.
 */
internal object AuthRetryMarker

@Singleton
class TokenRefreshAuthenticator @Inject constructor(
    private val sessionDataStore: SessionDataStore,
    @Named("refresh") private val refreshApi: GanjinehApiService,
    private val json: Json,
) : Authenticator {

    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val originalRequest = response.request
        val path = originalRequest.url.encodedPath
        if (path in EXCLUDED_AUTH_PATHS) {
            return null
        }

        val authHeader = originalRequest.header("Authorization") ?: return null
        if (!authHeader.startsWith(BEARER_PREFIX)) {
            return null
        }
        val failedToken = authHeader.removePrefix(BEARER_PREFIX).trim()
        if (failedToken.isEmpty()) {
            return null
        }

        // Enforce at most 1 authentication retry per request via response chain + internal tag.
        if (responseCount(response) >= 2 || originalRequest.tag(AuthRetryMarker::class.java) != null) {
            return null
        }

        synchronized(refreshLock) {
            val currentSession = runBlocking {
                sessionDataStore.getCurrentSession()
            }

            // Another concurrent request already rotated the access token -> reuse it without calling /refresh.
            val currentAccess = currentSession.accessToken
            if (currentSession.isAuthenticated && !currentAccess.isNullOrBlank() && currentAccess != failedToken) {
                return rebuildWithToken(originalRequest, currentAccess)
            }

            val refreshToken = currentSession.refreshToken
            if (refreshToken.isNullOrBlank()) {
                runBlocking { sessionDataStore.clearSession() }
                return null
            }

            return executeRefreshAndBuildRetry(originalRequest, refreshToken)
        }
    }

    private fun executeRefreshAndBuildRetry(
        originalRequest: Request,
        refreshToken: String,
    ): Request? {
        val callResponse = try {
            // Synchronous Call.execute() on dedicated non-authenticated client avoids coroutine dispatcher deadlocks.
            refreshApi.refreshSessionCall(RefreshRequestDto(refreshToken)).execute()
        } catch (_: IOException) {
            // Transient network/timeout failure -> preserve valid stored credentials.
            return null
        } catch (_: Exception) {
            // Unexpected serialization/runtime error -> preserve stored credentials.
            return null
        }

        if (callResponse.code() == 401) {
            // Definitive 401 from /auth/refresh (invalid/revoked/reused refresh token) -> clear session.
            runBlocking { sessionDataStore.clearSession() }
            return null
        }

        if (!callResponse.isSuccessful) {
            // 5xx or temporary server unavailability -> preserve credentials.
            return null
        }

        val body = callResponse.body() ?: return null
        if (!body.ok) {
            val code = body.error?.code
            if (code == "INVALID_SESSION" || code == "UNAUTHORIZED") {
                runBlocking { sessionDataStore.clearSession() }
            }
            return null
        }

        val rotated = body.data ?: return null
        if (!isValidAuthSession(rotated)) {
            // Incomplete refresh response -> preserve existing credentials rather than corrupting state.
            return null
        }

        runBlocking {
            sessionDataStore.saveSession(
                accessToken = rotated.accessToken,
                refreshToken = rotated.refreshToken,
                userId = rotated.user.id,
                identifier = rotated.user.identifier,
                displayName = rotated.user.displayName,
                contactPhone = rotated.user.contactPhone,
            )
        }

        return rebuildWithToken(originalRequest, rotated.accessToken)
    }

    private fun isValidAuthSession(session: AuthSessionDto): Boolean =
        session.accessToken.isNotBlank() &&
            session.refreshToken.isNotBlank() &&
            session.user.id.isNotBlank() &&
            session.user.identifier.isNotBlank() &&
            session.user.displayName.isNotBlank()

    private fun rebuildWithToken(request: Request, newAccessToken: String): Request =
        request.newBuilder()
            .header("Authorization", "$BEARER_PREFIX$newAccessToken")
            .tag(AuthRetryMarker::class.java, AuthRetryMarker)
            .build()

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    companion object {
        private const val BEARER_PREFIX = "Bearer "
        private val EXCLUDED_AUTH_PATHS = setOf(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
        )
    }
}
