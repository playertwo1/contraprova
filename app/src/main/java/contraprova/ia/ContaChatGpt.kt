package contraprova.ia

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

internal data class CallbackOAuth(
    val code: String,
    val state: String,
    val clientId: String?,
)

internal data class TokensChatGpt(
    val access: String,
    val refresh: String,
    val id: String,
    val expiraEm: Long,
)

internal fun pkceS256(verifier: String): String = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

private fun b64url(bytes: ByteArray) =
    java.util.Base64
        .getUrlEncoder()
        .withoutPadding()
        .encodeToString(bytes)

private fun aleatorio(bytes: Int = 32): String = b64url(ByteArray(bytes).also(java.security.SecureRandom()::nextBytes))

private fun query(values: Map<String, String>) = values.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

internal fun urlAutorizacaoChatGpt(
    clientId: String,
    hostId: String,
    callback: String,
    state: String,
    nonce: String,
    verifier: String,
    inicial: Boolean,
): String {
    val args =
        linkedMapOf(
            "client_id" to clientId,
            "ext_agent_host_id" to hostId,
            "response_type" to "code",
            "redirect_uri" to callback,
            "scope" to "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct",
            "resource" to "https://api.openai.com/v1",
            "state" to state,
            "nonce" to nonce,
            "code_challenge_method" to "S256",
            "code_challenge" to pkceS256(verifier),
        )
    if (inicial) args["agent_name_hint"] = "Contraprova"
    return "https://auth.openai.com/api/accounts/authorize?${query(args)}"
}

internal fun parseCallbackChatGpt(
    target: String,
    expectedState: String,
): CallbackOAuth {
    val params =
        URI(target).rawQuery.orEmpty().split('&').filter(String::isNotBlank).associate {
            val pair = it.split('=', limit = 2)
            URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
        }
    if (params["state"] != expectedState) throw ErroIa("Resposta de login inválida")
    if (params.containsKey("error")) throw ErroIa("Login com ChatGPT cancelado ou recusado")
    val code =
        params["code"]?.takeIf(String::isNotBlank) ?: throw ErroIa("Resposta de login incompleta")
    return CallbackOAuth(code, expectedState, params["client_id"]?.takeIf(String::isNotBlank))
}

/** Espera o callback OAuth no loopback. Cancelar fecha o socket e libera a porta imediatamente. */
internal suspend fun lerCallbackLoopback(
    server: ServerSocket,
    redirect: String,
    state: String,
    esperaMs: Long = 5 * 60 * 1000L,
): CallbackOAuth =
    suspendCancellableCoroutine { espera ->
        espera.invokeOnCancellation { runCatching { server.close() } }
        Dispatchers.IO.asExecutor().execute {
            val resultado = runCatching { aceitarCallbackLoopback(server, redirect, state, esperaMs) }
            if (espera.isActive) {
                espera.resumeWith(resultado)
            }
        }
    }

private fun aceitarCallbackLoopback(
    server: ServerSocket,
    redirect: String,
    state: String,
    esperaMs: Long,
): CallbackOAuth {
    // O navegador pode abrir conexões vazias (pré-conexão) ou pedir /favicon.ico: ignore até chegar o callback.
    val limite = System.nanoTime() + esperaMs * 1_000_000L
    while (true) {
        val restanteMs = (limite - System.nanoTime()) / 1_000_000L
        if (restanteMs <= 0L) throw SocketTimeoutException()
        server.soTimeout = restanteMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val socket = server.accept()
        socket.soTimeout = restanteMs.coerceAtMost(10_000L).toInt()
        socket.use { s ->
            val reader = s.getInputStream().bufferedReader(Charsets.US_ASCII)
            val request = runCatching { reader.readLine() }.getOrNull().orEmpty().split(' ')
            if (request.size < 2 || request[0] != "GET") return@use
            while (runCatching { reader.readLine() }.getOrNull()?.isNotEmpty() == true) { }
            val requestUri = runCatching { URI(request[1]) }.getOrNull()
            if (requestUri?.rawPath != "/auth/callback") {
                runCatching { responder(s, "404 Not Found", "") }
                return@use
            }
            val target = URI(redirect).resolve(requestUri).toString()
            val result =
                try {
                    parseCallbackChatGpt(target, state)
                } catch (e: ErroIa) {
                    runCatching {
                        responder(s, "400 Bad Request", "Login inválido. Volte ao Contraprova.")
                    }
                    throw e
                }
            runCatching {
                responder(s, "200 OK", "Volte agora ao Contraprova para concluir o login.")
            }
            return result
        }
    }
}

private fun responder(
    socket: java.net.Socket,
    status: String,
    text: String,
) {
    val html =
        "<!doctype html><meta charset=utf-8><title>Contraprova</title><p>$text</p>".toByteArray(
            Charsets.UTF_8,
        )
    socket.getOutputStream().apply {
        write(
            "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: ${html.size}\r\n\r\n".toByteArray(),
        )
        write(html)
        flush()
    }
}

// Só repetimos a conexão antes de enviar qualquer código ou token.
private suspend fun conectarComDns(criar: () -> HttpsURLConnection): HttpsURLConnection {
    for (espera in listOf(0L, 1_000L, 3_000L, 7_000L)) {
        kotlinx.coroutines.delay(espera)
        val conexao = criar()
        try {
            conexao.connect()
            return conexao
        } catch (_: java.net.UnknownHostException) {
            conexao.disconnect()
        }
    }
    throw erroRedeIa(
        "O celular não conseguiu localizar auth.openai.com. Troque entre Wi-Fi e dados móveis e tente novamente. Se persistir, confira o DNS privado ou a VPN.",
    )
}

/** Cliente público OSS: tokens, client_id e ID token cifrados em AES-GCM/AndroidKeyStore. */
class ContaChatGpt(
    context: Context,
) {
    private val prefs =
        context.applicationContext.getSharedPreferences(
            "contraprova_siwc",
            Context.MODE_PRIVATE,
        )
    private val cofre = CofreKeystore(prefs, ALIAS)
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshMutex = Mutex()

    suspend fun entrar(
        aguardarRetorno: suspend () -> Unit,
        abrir: (Uri) -> Unit,
    ) = withContext(Dispatchers.IO) {
        var etapa = "preparar o login"
        try {
            val hostId =
                prefs.getString("host_id", null) ?: "urn:uuid:${UUID.randomUUID()}".also {
                    if (!prefs
                            .edit()
                            .putString(
                                "host_id",
                                it,
                            ).commit()
                    ) {
                        throw ErroIa("Não foi possível preparar o login")
                    }
                }
            val oldClient = cofre.ler("client_id", ERRO_SESSAO)
            val state = aleatorio()
            val nonce = aleatorio()
            val verifier = aleatorio(48)
            val loopback = java.net.InetAddress.getByName("127.0.0.1")
            // Porta do exemplo oficial (1455); se ocupada, outra porta (a doc só permite variar a porta).
            val server =
                runCatching {
                    ServerSocket(1455, 5, loopback)
                }.getOrElse { ServerSocket(0, 5, loopback) }
            val callbackUri = "http://127.0.0.1:${server.localPort}/auth/callback"
            try {
                withContext(Dispatchers.Main) {
                    abrir(
                        Uri.parse(
                            urlAutorizacaoChatGpt(
                                oldClient ?: "dynamic_agent_client",
                                hostId,
                                callbackUri,
                                state,
                                nonce,
                                verifier,
                                oldClient == null,
                            ),
                        ),
                    )
                }
                etapa = "receber a volta do navegador"
                val callback = server.use { lerCallbackLoopback(it, callbackUri, state) }
                val issued =
                    if (oldClient ==
                        null
                    ) {
                        callback.clientId ?: throw ErroIa("Registro ChatGPT não foi concluído")
                    } else {
                        if (callback.clientId != null &&
                            callback.clientId != oldClient
                        ) {
                            throw ErroIa("Registro ChatGPT não corresponde a esta conta")
                        }
                        oldClient
                    }
                // O navegador ainda pode estar em primeiro plano, com a rede do app restrita.
                aguardarRetorno()
                etapa = "trocar o código por credenciais"
                val tokenResponse =
                    postForm(
                        "https://auth.openai.com/api/accounts/oauth/token",
                        mapOf(
                            "grant_type" to "authorization_code",
                            "client_id" to issued,
                            "code" to callback.code,
                            "code_verifier" to verifier,
                            "redirect_uri" to callbackUri,
                            "resource" to "https://api.openai.com/v1",
                        ),
                    )
                // RFC 6749 §5.1: sem "scope" na resposta, vale o escopo pedido.
                val granted =
                    tokenResponse["scope"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.split(' ')
                        ?.toSet()
                        ?: setOf(
                            "openid",
                            "profile",
                            "email",
                            "offline_access",
                            "resource.invoke",
                            "chatgpt.tokens.use.direct",
                        )
                val access =
                    tokenResponse["access_token"]?.jsonPrimitive?.contentOrNull
                        ?: throw ErroIa("OpenAI não devolveu credenciais")
                val refresh =
                    tokenResponse["refresh_token"]?.jsonPrimitive?.contentOrNull
                        ?: throw ErroIa("OpenAI não autorizou sessão renovável")
                val idToken =
                    tokenResponse["id_token"]?.jsonPrimitive?.contentOrNull
                        ?: throw ErroIa("OpenAI não devolveu identidade")
                if (!granted.containsAll(
                        setOf(
                            "openid",
                            "profile",
                            "email",
                            "offline_access",
                            "resource.invoke",
                            "chatgpt.tokens.use.direct",
                        ),
                    )
                ) {
                    throw ErroIa("Permissão de uso do plano ChatGPT não concedida")
                }
                etapa = "validar a identidade"
                val claims = validarIdToken(idToken, issued, nonce)
                etapa = "guardar a sessão"
                val subAntigo = cofre.ler("subject", ERRO_SESSAO)
                if (subAntigo != null &&
                    oldClient == issued &&
                    claims["sub"]?.jsonPrimitive?.content != subAntigo
                ) {
                    throw ErroIa("A conta ChatGPT mudou durante o login")
                }
                cofre.gravar(
                    mapOf(
                        "client_id" to issued,
                        "access" to access,
                        "refresh" to refresh,
                        "id" to idToken,
                        "subject" to claims["sub"]!!.jsonPrimitive.content,
                        "expires" to
                            (
                                System.currentTimeMillis() / 1000 +
                                    (
                                        tokenResponse["expires_in"]?.jsonPrimitive?.longOrNull
                                            ?: 3600
                                    )
                            ).toString(),
                    ),
                    ERRO_GRAVAR,
                )
            } finally {
                runCatching { server.close() }
            }
        } catch (
            e: ErroIa,
        ) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (
            e: Exception,
        ) {
            throw ErroIa("Não foi possível $etapa (${e.javaClass.simpleName})")
        }
    }

    suspend fun token(): String =
        refreshMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val access =
                        cofre.ler("access", ERRO_SESSAO)
                            ?: throw ErroIa("Entre com ChatGPT para continuar", TipoErroIa.AUTENTICACAO)
                    val exp = cofre.ler("expires", ERRO_SESSAO)?.toLongOrNull() ?: 0L
                    if (exp > System.currentTimeMillis() / 1000 + 60) return@withContext access
                    val clientId =
                        cofre.ler("client_id", ERRO_SESSAO)
                            ?: throw ErroIa("Entre com ChatGPT novamente", TipoErroIa.AUTENTICACAO)
                    val refresh =
                        cofre.ler("refresh", ERRO_SESSAO)
                            ?: throw ErroIa("Entre com ChatGPT novamente", TipoErroIa.AUTENTICACAO)
                    val body =
                        postForm(
                            "https://auth.openai.com/api/accounts/oauth/token",
                            mapOf(
                                "grant_type" to "refresh_token",
                                "client_id" to clientId,
                                "refresh_token" to refresh,
                                "resource" to "https://api.openai.com/v1",
                            ),
                        )
                    val novo = body["access_token"]!!.jsonPrimitive.content
                    val renovacao = body["refresh_token"]!!.jsonPrimitive.content
                    val expira =
                        System.currentTimeMillis() / 1000 +
                            (body["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600)
                    cofre.gravar(
                        mapOf(
                            "access" to novo,
                            "refresh" to renovacao,
                            "expires" to expira.toString(),
                        ),
                        ERRO_GRAVAR,
                    )
                    novo
                } catch (
                    e: ErroIa,
                ) {
                    throw e
                } catch (
                    _: Exception,
                ) {
                    throw ErroIa("Sessão ChatGPT inválida; entre novamente", TipoErroIa.AUTENTICACAO)
                }
            }
        }

    suspend fun sair(): Boolean =
        withContext(Dispatchers.IO) {
            val remote =
                try {
                    val discovery =
                        (
                            java.net
                                .URL(
                                    "https://auth.openai.com/.well-known/openid-configuration",
                                ).openConnection() as HttpsURLConnection
                        ).apply {
                            connectTimeout = 10_000
                            readTimeout = 15_000
                        }
                    val revocationEndpoint =
                        json
                            .parseToJsonElement(
                                discovery.inputStream.bufferedReader().use {
                                    it.readText()
                                },
                            ).jsonObject["revocation_endpoint"]
                            ?.jsonPrimitive
                            ?.content
                            ?: throw IllegalStateException()
                    val clientId = cofre.ler("client_id", ERRO_SESSAO) ?: throw IllegalStateException()
                    val refresh = cofre.ler("refresh", ERRO_SESSAO) ?: throw IllegalStateException()
                    val c =
                        (
                            java.net
                                .URL(
                                    revocationEndpoint,
                                ).openConnection() as HttpsURLConnection
                        ).apply {
                            requestMethod = "POST"
                            connectTimeout = 10_000
                            readTimeout = 15_000
                            doOutput =
                                true
                            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                        }
                    c.outputStream.use {
                        it.write(
                            query(
                                mapOf(
                                    "token" to refresh,
                                    "token_type_hint" to "refresh_token",
                                    "client_id" to clientId,
                                ),
                            ).toByteArray(Charsets.UTF_8),
                        )
                    }
                    c.responseCode == 200
                } catch (_: Exception) {
                    false
                }
            cofre.limpar(CHAVES_SESSAO)
            remote
        }

    fun conectado() = cofre.contem("access", "client_id")

    private suspend fun postForm(
        url: String,
        fields: Map<String, String>,
    ): JsonObject {
        val c =
            conectarComDns {
                (java.net.URL(url).openConnection() as HttpsURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    doOutput =
                        true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }
            }
        c.outputStream.use { it.write(query(fields).toByteArray(Charsets.UTF_8)) }
        if (c.responseCode !in 200..299) {
            // Só o código de erro OAuth (ex.: invalid_grant); nunca tokens.
            val codigo =
                runCatching {
                    json
                        .parseToJsonElement(
                            c.errorStream.bufferedReader().use {
                                it.readText()
                            },
                        ).jsonObject["error"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                }.getOrNull()
            throw ErroIa(
                "OpenAI recusou a operação de login (HTTP ${c.responseCode}${codigo?.let {
                    ", $it"
                } ?: ""})",
            )
        }
        return json
            .parseToJsonElement(
                c.inputStream.bufferedReader().use {
                    it.readText()
                },
            ).jsonObject
    }

    private suspend fun validarIdToken(
        jwt: String,
        clientId: String,
        nonce: String,
    ): JsonObject {
        val parts = jwt.split('.')
        if (parts.size != 3) throw ErroIa("Identidade ChatGPT inválida")
        val header =
            json
                .parseToJsonElement(
                    String(
                        Base64.decode(
                            parts[0],
                            Base64.URL_SAFE or Base64.NO_WRAP,
                        ),
                    ),
                ).jsonObject
        if (header["alg"]?.jsonPrimitive?.content !=
            "RS256"
        ) {
            throw ErroIa("Assinatura de identidade inválida")
        }
        val jwksConn =
            conectarComDns {
                (
                    java.net
                        .URL(
                            "https://auth.openai.com/.well-known/jwks.json",
                        ).openConnection() as HttpsURLConnection
                ).apply {
                    connectTimeout =
                        10_000
                    readTimeout = 15_000
                }
            }
        val keys =
            json
                .parseToJsonElement(
                    jwksConn.inputStream.bufferedReader().use {
                        it.readText()
                    },
                ).jsonObject["keys"]!!
                .jsonArray
        val jwk =
            keys
                .firstOrNull {
                    it.jsonObject["kid"]?.jsonPrimitive?.content ==
                        header["kid"]?.jsonPrimitive?.content
                }?.jsonObject
                ?: throw ErroIa("Chave de identidade desconhecida")
        val n =
            java.math.BigInteger(
                1,
                Base64.decode(
                    jwk["n"]!!.jsonPrimitive.content,
                    Base64.URL_SAFE or Base64.NO_WRAP,
                ),
            )
        val e =
            java.math.BigInteger(
                1,
                Base64.decode(
                    jwk["e"]!!.jsonPrimitive.content,
                    Base64.URL_SAFE or Base64.NO_WRAP,
                ),
            )
        val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
        val verifier =
            Signature.getInstance("SHA256withRSA").apply {
                initVerify(key)
                update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
            }
        if (!verifier.verify(
                Base64.decode(parts[2], Base64.URL_SAFE or Base64.NO_WRAP),
            )
        ) {
            throw ErroIa("Assinatura de identidade inválida")
        }
        val claims =
            json
                .parseToJsonElement(
                    String(
                        Base64.decode(
                            parts[1],
                            Base64.URL_SAFE or Base64.NO_WRAP,
                        ),
                    ),
                ).jsonObject
        val aud = claims["aud"]
        val audienceOk =
            aud?.let {
                if (it is JsonArray) {
                    it.any { a -> a.jsonPrimitive.content == clientId }
                } else {
                    it.jsonPrimitive.content ==
                        clientId
                }
            }
                ?: false
        if (claims["iss"]?.jsonPrimitive?.content != "https://auth.openai.com" ||
            !audienceOk ||
            (claims["exp"]?.jsonPrimitive?.longOrNull ?: 0) <= System.currentTimeMillis() / 1000 ||
            claims["nonce"]?.jsonPrimitive?.content != nonce ||
            claims["sub"]?.jsonPrimitive?.content.isNullOrBlank()
        ) {
            throw ErroIa("Identidade ChatGPT não pôde ser validada")
        }
        return claims
    }

    private companion object {
        const val ALIAS = "contraprova_chatgpt_aes_gcm"
        const val ERRO_SESSAO = "Sessão ChatGPT inválida"
        const val ERRO_GRAVAR = "Não foi possível guardar a sessão com segurança"
        val CHAVES_SESSAO = listOf("client_id", "access", "refresh", "id", "subject", "expires")
    }
}

class ContaUnificada(
    private val api: ContaKeystore,
    private val chatGpt: ContaChatGpt,
) : Conta {
    override fun estado(): EstadoConta =
        when {
            chatGpt.conectado() -> EstadoConta.CHATGPT
            api.estado() == EstadoConta.CHAVE_API -> EstadoConta.CHAVE_API
            else -> EstadoConta.DESCONECTADA
        }

    override suspend fun definirChaveApi(chave: String) = api.definirChaveApi(chave)

    override suspend fun entrarComChatGpt(
        aguardarRetorno: suspend () -> Unit,
        abrirNavegador: (Uri) -> Unit,
    ) = chatGpt.entrar(aguardarRetorno, abrirNavegador)

    override suspend fun sair(): Boolean {
        val remotoOk = if (chatGpt.conectado()) chatGpt.sair() else true
        api.sair()
        return remotoOk
    }

    override suspend fun credencialParaUso(): CredencialIa =
        if (estado() ==
            EstadoConta.CHATGPT
        ) {
            CredencialIa(chatGpt.token(), true)
        } else {
            api.credencialParaUso()
        }
}
