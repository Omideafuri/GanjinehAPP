package ir.ganjineh.app.core.network

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import ir.ganjineh.app.core.datastore.SessionCipher
import ir.ganjineh.app.core.datastore.SessionDataStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class TokenRefreshAuthenticatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var serverSocket: ServerSocket
    private val serverRunning = AtomicBoolean(true)
    private val serverPool = Executors.newCachedThreadPool()
    private lateinit var baseUrl: String
    private lateinit var sessionDataStore: SessionDataStore
    private lateinit var client: OkHttpClient
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val refreshCalls = AtomicInteger(0)
    private val lastRetryHeaderSeen = AtomicReference<String?>(null)
    private val refreshBehavior = AtomicReference<() -> Pair<Int, String>>()
    private val protectedBehavior = AtomicReference<(String?) -> Pair<Int, String>>()

    @Before
    fun setUp() = runTest {
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        baseUrl = "http://127.0.0.1:${serverSocket.localPort}/"

        serverPool.submit {
            while (serverRunning.get()) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                serverPool.submit { handleSocket(socket) }
            }
        }

        val rawStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.root, "auth_test.preferences_pb") },
        )
        sessionDataStore = SessionDataStore.forTests(rawStore, TestAesCipher())
        sessionDataStore.saveSession(
            accessToken = "old-access-token",
            refreshToken = "old-refresh-token-123456",
            userId = "usr-1",
            identifier = "09111234567",
            displayName = "امید",
            contactPhone = "09111234567",
        )

        val refreshClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
        val refreshApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(refreshClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GanjinehApiService::class.java)

        val authenticator = TokenRefreshAuthenticator(sessionDataStore, refreshApi, json)
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .authenticator(authenticator)
            .build()
    }

    @After
    fun tearDown() {
        serverRunning.set(false)
        runCatching { serverSocket.close() }
        serverPool.shutdownNow()
    }

    private fun handleSocket(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(" ").getOrNull(1) ?: "/"
            val headers = mutableMapOf<String, String>()
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val name = line.substring(0, idx).trim().lowercase()
                    val value = line.substring(idx + 1).trim()
                    headers[name] = value
                    if (name == "content-length") {
                        contentLength = value.toIntOrNull() ?: 0
                    }
                }
            }
            if (contentLength > 0) {
                val buf = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(buf, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
            }

            val (code, body) = when (path) {
                "/api/v1/auth/refresh" -> {
                    refreshCalls.incrementAndGet()
                    refreshBehavior.get().invoke()
                }
                "/api/v1/profile" -> {
                    lastRetryHeaderSeen.set(headers["x-ganjineh-auth-retry"])
                    protectedBehavior.get().invoke(headers["authorization"])
                }
                "/api/v1/auth/login" -> {
                    401 to """{"ok":false,"error":{"code":"INVALID_CREDENTIALS","message":"bad"}}"""
                }
                else -> 404 to """{"ok":false}"""
            }

            val bodyBytes = body.toByteArray(Charsets.UTF_8)
            val statusText = when (code) {
                200 -> "OK"
                401 -> "Unauthorized"
                500 -> "Internal Server Error"
                else -> "Error"
            }
            val resp = buildString {
                append("HTTP/1.1 $code $statusText\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = s.getOutputStream()
            out.write(resp.toByteArray(Charsets.US_ASCII))
            out.write(bodyBytes)
            out.flush()
        }
    }

    @Test
    fun `concurrent 401 responses trigger exactly one refresh and reuse rotated token`() = runTest {
        refreshBehavior.set {
            Thread.sleep(80)
            200 to validRefreshPayload("new-access-token", "new-refresh-token-654321")
        }
        protectedBehavior.set { auth ->
            if (auth == "Bearer new-access-token") {
                200 to """{"ok":true}"""
            } else {
                401 to """{"ok":false,"error":{"code":"UNAUTHORIZED","message":"expired"}}"""
            }
        }

        val pool = Executors.newFixedThreadPool(4)
        val startGate = CountDownLatch(1)
        val tasks = (1..4).map {
            pool.submit(
                Callable {
                    startGate.await(2, TimeUnit.SECONDS)
                    val req = Request.Builder()
                        .url("${baseUrl}api/v1/profile")
                        .header("Authorization", "Bearer old-access-token")
                        .build()
                    client.newCall(req).execute().use { it.code }
                },
            )
        }
        startGate.countDown()
        val codes = tasks.map { it.get(5, TimeUnit.SECONDS) }
        pool.shutdown()

        assertEquals(listOf(200, 200, 200, 200), codes)
        assertEquals(1, refreshCalls.get())
        assertNull(lastRetryHeaderSeen.get())

        val stored = sessionDataStore.getCurrentSession()
        assertEquals("new-access-token", stored.accessToken)
        assertEquals("new-refresh-token-654321", stored.refreshToken)
    }

    @Test
    fun `definitive 401 on refresh clears stored credentials to guest mode`() = runTest {
        refreshBehavior.set {
            401 to """{"ok":false,"error":{"code":"INVALID_SESSION","message":"revoked"}}"""
        }
        protectedBehavior.set {
            401 to """{"ok":false,"error":{"code":"UNAUTHORIZED","message":"expired"}}"""
        }

        val req = Request.Builder()
            .url("${baseUrl}api/v1/profile")
            .header("Authorization", "Bearer old-access-token")
            .build()
        val code = client.newCall(req).execute().use { it.code }
        assertEquals(401, code)
        assertEquals(1, refreshCalls.get())

        val stored = sessionDataStore.getCurrentSession()
        assertFalse(stored.isAuthenticated)
        assertNull(stored.accessToken)
        assertNull(stored.refreshToken)
    }

    @Test
    fun `transient 500 and incomplete refresh payloads preserve stored credentials`() = runTest {
        protectedBehavior.set {
            401 to """{"ok":false,"error":{"code":"UNAUTHORIZED","message":"expired"}}"""
        }

        // Case 1: HTTP 500
        refreshBehavior.set { 500 to """{"ok":false,"error":{"code":"INTERNAL_ERROR","message":"boom"}}""" }
        val req1 = Request.Builder()
            .url("${baseUrl}api/v1/profile")
            .header("Authorization", "Bearer old-access-token")
            .build()
        assertEquals(401, client.newCall(req1).execute().use { it.code })
        assertTrue(sessionDataStore.getCurrentSession().isAuthenticated)
        assertEquals("old-refresh-token-123456", sessionDataStore.getCurrentSession().refreshToken)

        // Case 2: Incomplete 200 refresh payload (blank refreshToken)
        refreshBehavior.set { 200 to validRefreshPayload("new-acc", "") }
        assertEquals(401, client.newCall(req1).execute().use { it.code })
        assertTrue(sessionDataStore.getCurrentSession().isAuthenticated)
        assertEquals("old-refresh-token-123456", sessionDataStore.getCurrentSession().refreshToken)

        // Case 3: Malformed JSON from /auth/refresh
        refreshBehavior.set { 200 to "{not-json" }
        assertEquals(401, client.newCall(req1).execute().use { it.code })
        assertTrue(sessionDataStore.getCurrentSession().isAuthenticated)
    }

    @Test
    fun `auth endpoints and repeated 401 retries never loop`() = runTest {
        refreshBehavior.set {
            200 to validRefreshPayload("still-rejected-token", "new-refresh-token-999999")
        }
        protectedBehavior.set {
            401 to """{"ok":false,"error":{"code":"UNAUTHORIZED","message":"still rejected"}}"""
        }

        val profileReq = Request.Builder()
            .url("${baseUrl}api/v1/profile")
            .header("Authorization", "Bearer old-access-token")
            .build()
        assertEquals(401, client.newCall(profileReq).execute().use { it.code })
        assertEquals(1, refreshCalls.get())

        val loginReq = Request.Builder()
            .url("${baseUrl}api/v1/auth/login")
            .header("Authorization", "Bearer old-access-token")
            .build()
        assertEquals(401, client.newCall(loginReq).execute().use { it.code })
        assertEquals(1, refreshCalls.get())
    }

    private fun validRefreshPayload(access: String, refresh: String): String =
        """{"ok":true,"data":{"accessToken":"$access","refreshToken":"$refresh","expiresAt":"2026-12-14T00:00:00Z","user":{"id":"usr-1","identifier":"09111234567","identifierType":"phone","displayName":"امید","contactPhone":"09111234567","createdAt":"2026-12-07T00:00:00Z"}}}"""
}

private class TestAesCipher : SessionCipher {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val random = SecureRandom()
    private val aad = "ganjineh_session_v1".toByteArray(Charsets.UTF_8)

    override fun encrypt(plaintext: String): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return "v1:${enc.encodeToString(iv)}:${enc.encodeToString(ct)}"
    }

    override fun decrypt(payload: String): String {
        val parts = payload.split(':')
        val dec = Base64.getDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, dec.decode(parts[1])))
        cipher.updateAAD(aad)
        return String(cipher.doFinal(dec.decode(parts[2])), Charsets.UTF_8)
    }
}
