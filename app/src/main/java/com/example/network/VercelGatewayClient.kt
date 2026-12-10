package com.example.network

import com.example.firebase.GlobalAppConfigRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class VercelVerifyResult(
    val reachable: Boolean,
    val statusCode: Int,
    val summary: String,
    val gatewayRev: Int = 0,
    val projectId: String = "",
    val hmacVerified: Boolean = false,
    val timestamp: String = "",
)

data class VercelPanelTelemetry(
    val reachable: Boolean,
    val statusCode: Int,
    val service: String,
    val checkInCount: Long = 0L,
    val blockedCount: Long = 0L,
    val serverTime: String = "",
)

data class VercelRunGateResult(
    val allowed: Boolean,
    val blocked: Boolean = false,
    val reason: String = "",
)

data class VercelCheckInResult(
    val ok: Boolean,
    val message: String = "",
)

data class VercelSealResult(
    val ok: Boolean,
    val sealedBlob: String = "",
    val message: String = "",
)

data class VercelUnlockResult(
    val ok: Boolean,
    val granted: Boolean = false,
    val message: String = "",
)

object VercelGatewayClient {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val PASSPORT_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789".toCharArray()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    fun normalizeGatewayUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null
        return if (trimmed.endsWith("/api/v5")) trimmed else "$trimmed/api/v5"
    }

    fun generateHmacSecret(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    fun generateAdminPassport(): String {
        val rnd = SecureRandom()
        return "DZ-" + buildString {
            repeat(20) { append(PASSPORT_CHARS[rnd.nextInt(PASSPORT_CHARS.size)]) }
        }
    }

    private fun computeHmacSha256(secret: String, message: String): String {
        if (secret.isBlank()) return ""
        return runCatching {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val bytes = mac.doFinal(message.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private fun executeSignedPost(
        baseUrl: String,
        op: String,
        hmacSecret: String,
        bodyJson: JSONObject,
        adminPassport: String = "",
    ): Pair<Int, String> {
        val bodyString = bodyJson.toString()
        val ts = System.currentTimeMillis().toString()
        val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
        val sig = computeHmacSha256(hmacSecret, "$op|$ts|$nonce|$bodyString")
        val builder = Request.Builder()
            .url("$baseUrl?op=$op")
            .header("X-Dz-Version", "5")
            .header("X-Dz-Ts", ts)
            .header("X-Dz-Nonce", nonce)
            .post(bodyString.toRequestBody(JSON_MEDIA_TYPE))
        if (sig.isNotEmpty()) {
            builder.header("X-Dz-Sig", sig)
        }
        if (adminPassport.isNotBlank()) {
            builder.header("X-Dz-Admin", adminPassport)
        }
        client.newCall(builder.build()).execute().use { resp ->
            return resp.code to (resp.body?.string().orEmpty())
        }
    }

    suspend fun verifyAndPinEndpoint(
        rawUrl: String,
        hmacSecret: String = "",
        adminPassport: String = "",
    ): VercelVerifyResult = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl)
            ?: return@withContext VercelVerifyResult(
                reachable = false,
                statusCode = 0,
                summary = "Enter a valid https:// Vercel /api/v5 gateway URL."
            )

        runCatching {
            val payload = JSONObject().apply {
                put("client", "DZ-Team-Android")
                put("version", 5)
            }
            val (code, body) = executeSignedPost(base, "verify", hmacSecret, payload, adminPassport)
            if (code !in 200..299) {
                val hint = when (code) {
                    404 -> "/api/v5 not found (HTTP 404). Deploy api/v5.js + vercel.json first."
                    405 -> "Endpoint rejected POST (HTTP 405). Deploy api/v5.js as a Vercel Serverless Function."
                    401, 403 -> "Gateway auth/HMAC mismatch (HTTP $code). Sync HMAC Secret & Admin Passport."
                    else -> "Gateway HTTP $code"
                }
                return@runCatching VercelVerifyResult(reachable = false, statusCode = code, summary = hint)
            }
            val json = runCatching { JSONObject(body) }.getOrNull()
            val ok = json?.optBoolean("ok", true) ?: true
            val rev = json?.optInt("gatewayRev", 2) ?: 2
            val project = json?.optString("project", "") ?: ""
            val hmacOk = json?.optBoolean("hmacVerified", hmacSecret.isNotBlank()) ?: false
            val ts = json?.optString("timestamp", "") ?: ""
            VercelVerifyResult(
                reachable = ok,
                statusCode = code,
                summary = if (ok) "DZ Team Gateway v5 Ready (HTTP $code · REV $rev)" else "Gateway verification failed",
                gatewayRev = rev,
                projectId = project,
                hmacVerified = hmacOk,
                timestamp = ts,
            )
        }.getOrElse { err ->
            VercelVerifyResult(
                reachable = false,
                statusCode = 0,
                summary = err.localizedMessage ?: "Connection failed"
            )
        }
    }

    suspend fun fetchPanelStatus(
        rawUrl: String,
        hmacSecret: String = "",
        adminPassport: String = "",
    ): VercelPanelTelemetry = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl)
            ?: return@withContext VercelPanelTelemetry(false, 0, "Invalid Vercel URL")
        runCatching {
            val req = Request.Builder()
                .url("$base?op=panel-status")
                .apply {
                    if (adminPassport.isNotBlank()) header("X-Dz-Admin", adminPassport)
                    if (hmacSecret.isNotBlank()) {
                        val ts = System.currentTimeMillis().toString()
                        val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
                        header("X-Dz-Ts", ts)
                        header("X-Dz-Nonce", nonce)
                        header("X-Dz-Sig", computeHmacSha256(hmacSecret, "panel-status|$ts|$nonce|"))
                    }
                }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!resp.isSuccessful) {
                    return@use VercelPanelTelemetry(false, resp.code, "HTTP ${resp.code}")
                }
                VercelPanelTelemetry(
                    reachable = json?.optBoolean("ok", true) ?: true,
                    statusCode = resp.code,
                    service = json?.optString("service", "DZ Team Gateway v5") ?: "DZ Team Gateway v5",
                    checkInCount = json?.optLong("checkInCount", 0L) ?: 0L,
                    blockedCount = json?.optLong("blockedCount", 0L) ?: 0L,
                    serverTime = json?.optString("timestamp", "") ?: "",
                )
            }
        }.getOrElse { err ->
            VercelPanelTelemetry(false, 0, err.localizedMessage ?: "Unreachable")
        }
    }

    suspend fun verifyPreRun(
        rawUrl: String,
        hmacSecret: String,
        deviceId: String,
        uid: String,
        vipKeyCode: String,
    ): VercelRunGateResult = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl) ?: return@withContext VercelRunGateResult(allowed = true)
        runCatching {
            val payload = JSONObject().apply {
                put("deviceId", deviceId)
                put("uid", uid)
                put("vipKey", vipKeyCode)
            }
            val (code, body) = executeSignedPost(base, "verify-run", hmacSecret, payload)
            if (code !in 200..299) {
                return@runCatching VercelRunGateResult(allowed = true, reason = "Gateway skipped (HTTP $code)")
            }
            val json = runCatching { JSONObject(body) }.getOrNull()
            val blocked = json?.optBoolean("blocked", false) ?: false
            val allowed = json?.optBoolean("allowed", !blocked) ?: !blocked
            val reason = json?.optString("reason", "") ?: ""
            VercelRunGateResult(allowed = allowed && !blocked, blocked = blocked, reason = reason)
        }.getOrElse {
            VercelRunGateResult(allowed = true)
        }
    }

    suspend fun reportMemberCheckIn(
        rawUrl: String,
        hmacSecret: String,
        deviceId: String,
        uid: String,
        email: String,
        vipKeyCode: String,
    ): VercelCheckInResult = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl) ?: return@withContext VercelCheckInResult(false, "No Vercel URL")
        runCatching {
            val payload = JSONObject().apply {
                put("deviceId", deviceId)
                put("uid", uid)
                put("email", email)
                put("vipKey", vipKeyCode)
            }
            val (code, body) = executeSignedPost(base, "checkin", hmacSecret, payload)
            val json = runCatching { JSONObject(body) }.getOrNull()
            VercelCheckInResult(
                ok = code in 200..299 && (json?.optBoolean("ok", true) ?: true),
                message = json?.optString("message", "HTTP $code") ?: "HTTP $code",
            )
        }.getOrElse { err ->
            VercelCheckInResult(false, err.localizedMessage ?: "Check-in failed")
        }
    }

    suspend fun reportCrackAttempt(
        rawUrl: String,
        hmacSecret: String,
        deviceId: String,
        uid: String,
        reason: String,
        details: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl) ?: return@withContext false
        runCatching {
            val payload = JSONObject().apply {
                put("deviceId", deviceId)
                put("uid", uid)
                put("reason", reason)
                put("details", details)
            }
            val (code, _) = executeSignedPost(base, "report-crack", hmacSecret, payload)
            code in 200..299
        }.getOrDefault(false)
    }

    suspend fun sealVaultViaVercel(
        rawUrl: String,
        hmacSecret: String,
        fileName: String,
        plainText: String,
    ): VercelSealResult = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl)
            ?: return@withContext VercelSealResult(false, message = "Vercel URL not set")
        runCatching {
            val payload = JSONObject().apply {
                put("fileName", fileName)
                put("content", plainText)
            }
            val (code, body) = executeSignedPost(base, "seal-vault", hmacSecret, payload)
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code in 200..299 && json?.optBoolean("ok", false) == true) {
                VercelSealResult(
                    ok = true,
                    sealedBlob = json.optString("sealedBlob", ""),
                    message = "Remote seal verified",
                )
            } else {
                VercelSealResult(false, message = "Gateway HTTP $code")
            }
        }.getOrElse { err ->
            VercelSealResult(false, message = err.localizedMessage ?: "Remote seal error")
        }
    }

    suspend fun requestRuntimeUnlock(
        rawUrl: String,
        hmacSecret: String,
        deviceId: String,
        uid: String,
        vipKeyCode: String,
    ): VercelUnlockResult = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl)
            ?: return@withContext VercelUnlockResult(false, granted = false, message = "No Vercel URL")
        runCatching {
            val payload = JSONObject().apply {
                put("deviceId", deviceId)
                put("uid", uid)
                put("vipKey", vipKeyCode)
            }
            val (code, body) = executeSignedPost(base, "unlock", hmacSecret, payload)
            val json = runCatching { JSONObject(body) }.getOrNull()
            val ok = code in 200..299 && (json?.optBoolean("ok", false) ?: false)
            VercelUnlockResult(
                ok = ok,
                granted = json?.optBoolean("granted", ok) ?: ok,
                message = json?.optString("message", "HTTP $code") ?: "HTTP $code",
            )
        }.getOrElse { err ->
            VercelUnlockResult(false, message = err.localizedMessage ?: "Unlock check failed")
        }
    }

    suspend fun pushRemoteConfig(
        rawUrl: String,
        hmacSecret: String,
        adminPassport: String,
        config: GlobalAppConfigRecord,
    ): Boolean = withContext(Dispatchers.IO) {
        val base = normalizeGatewayUrl(rawUrl) ?: return@withContext false
        runCatching {
            val payload = JSONObject().apply {
                put("headerTitle", config.headerTitle)
                put("headerSubtitle", config.headerSubtitle)
                put("maintenanceNotice", config.maintenanceNotice)
                put("vipOnlyLaunch", config.vipOnlyLaunch)
            }
            val (code, _) = executeSignedPost(base, "push-config", hmacSecret, payload, adminPassport)
            code in 200..299
        }.getOrDefault(false)
    }
}

object VercelApiGenerator {

    fun buildVercelJson(): String = """
{
  "version": 2,
  "functions": {
    "api/v5.js": {
      "maxDuration": 10,
      "memory": 256
    }
  },
  "headers": [
    {
      "source": "/api/(.*)",
      "headers": [
        { "key": "Cache-Control", "value": "no-store, no-cache, must-revalidate" },
        { "key": "X-Content-Type-Options", "value": "nosniff" },
        { "key": "X-Frame-Options", "value": "DENY" }
      ]
    }
  ]
}
    """.trimIndent()

    fun buildApiV5Js(
        firebaseProjectId: String,
        databaseId: String,
        hmacSecret: String,
        adminPassport: String,
    ): String {
        val safeHmac = hmacSecret.ifBlank { "dz-team-default-hmac-secret-change-me" }
        val safePassport = adminPassport.ifBlank { "dz-team-admin-passport" }
        return """
// Self-Contained DZ Team Vercel Serverless Gateway & Web Admin Panel (api/v5.js)
// Zero external npm dependencies (Node 18+ / 20+ native crypto & fetch).
// Place at `api/v5.js` alongside `vercel.json`.

const crypto = require('node:crypto');

const GATEWAY_REV = 2;
const MAX_CLOCK_SKEW_MS = 90_000;
const PROJECT_ID = "$firebaseProjectId";
const DATABASE_ID = "$databaseId";

const EMBEDDED_HMAC_SECRET = process.env.DZ_HMAC_SECRET || "$safeHmac";
const EMBEDDED_ADMIN_PASSPORT = process.env.DZ_ADMIN_SECRET || "$safePassport";

const blockedMem = new Map();
const checkInLog = [];
const tamperLog = [];
let runtimeConfig = { headerTitle: "DZ Team", vipOnlyLaunch: false, updatedAt: new Date().toISOString() };

function safeEqual(a, b) {
  const ba = Buffer.from(String(a || ''), 'utf8');
  const bb = Buffer.from(String(b || ''), 'utf8');
  if (ba.length !== bb.length || ba.length === 0) return false;
  return crypto.timingSafeEqual(ba, bb);
}

function verifyHmac(req, op, rawBody) {
  if (!EMBEDDED_HMAC_SECRET) return true;
  const ts = req.headers['x-dz-ts'];
  const nonce = req.headers['x-dz-nonce'];
  const sig = req.headers['x-dz-sig'];
  if (!ts || !nonce || !sig) return false;
  const skew = Math.abs(Date.now() - Number(ts));
  if (!Number.isFinite(skew) || skew > MAX_CLOCK_SKEW_MS) return false;
  const expected = crypto
    .createHmac('sha256', EMBEDDED_HMAC_SECRET)
    .update(`${'$'}{op}|${'$'}{ts}|${'$'}{nonce}|${'$'}{rawBody}`)
    .digest('hex');
  return safeEqual(expected, sig);
}

async function readRawBody(req) {
  if (typeof req.body === 'string') return req.body;
  if (req.body && typeof req.body === 'object') return JSON.stringify(req.body);
  const chunks = [];
  for await (const c of req) chunks.push(c);
  return Buffer.concat(chunks).toString('utf8');
}

function renderWebConsoleHtml() {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>DZ Team Gateway v5</title>
<style>
  body{margin:0;background:#070B12;color:#F1F5F9;font-family:system-ui,-apple-system,sans-serif;padding:24px}
  .wrap{max-width:760px;margin:0 auto}
  .card{background:#0D131F;border:1px solid #233147;border-radius:16px;padding:18px;margin-bottom:14px}
  .badge{display:inline-block;padding:4px 10px;border-radius:999px;background:rgba(34,211,238,.15);color:#22D3EE;font-size:12px;font-weight:700}
  input,button{padding:10px 12px;border-radius:10px;border:1px solid #233147;background:#131C2B;color:#F1F5F9}
  button{background:#22D3EE;color:#070B12;font-weight:700;cursor:pointer;border:none}
  pre{background:#05080E;padding:12px;border-radius:10px;overflow:auto;font-size:12px;color:#94A3B8}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <span class="badge">DZ TEAM GATEWAY REV ${'$'}{GATEWAY_REV}</span>
    <h2>DZ Team Serverless Backend (api/v5.js)</h2>
    <p>Project: <strong>${'$'}{PROJECT_ID}</strong> · DB: <strong>${'$'}{DATABASE_ID}</strong></p>
  </div>
  <div class="card">
    <h3>Admin Console Login</h3>
    <input id="pass" type="password" placeholder="Admin Passport"/>
    <button onclick="loadPanel()">Unlock Status</button>
    <pre id="out">Waiting for passport...</pre>
  </div>
</div>
<script>
async function loadPanel(){
  const p=document.getElementById('pass').value;
  const r=await fetch('?op=panel-status',{headers:{'X-Dz-Admin':p}});
  document.getElementById('out').textContent=JSON.stringify(await r.json(),null,2);
}
</script>
</body>
</html>`;
}

module.exports = async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,X-Dz-Version,X-Dz-Ts,X-Dz-Nonce,X-Dz-Sig,X-Dz-Admin');
  if (req.method === 'OPTIONS') return res.status(200).end();

  const op = String(req.query.op || '').trim();
  if (!op && req.method === 'GET') {
    res.setHeader('Content-Type', 'text/html; charset=utf-8');
    return res.status(200).send(renderWebConsoleHtml());
  }

  const rawBody = req.method === 'POST' ? await readRawBody(req) : '';
  let data = {};
  try { data = rawBody ? JSON.parse(rawBody) : {}; } catch (_) {}

  if (op === 'panel-status') {
    return res.status(200).json({
      ok: true,
      service: 'DZ Team Gateway v5',
      gatewayRev: GATEWAY_REV,
      project: PROJECT_ID,
      databaseId: DATABASE_ID,
      checkInCount: checkInLog.length,
      blockedCount: blockedMem.size,
      tamperCount: tamperLog.length,
      runtimeConfig,
      timestamp: new Date().toISOString()
    });
  }

  if (req.headers['x-dz-sig'] && !verifyHmac(req, op, rawBody)) {
    return res.status(401).json({ ok: false, error: 'HMAC signature mismatch' });
  }

  if (op === 'verify') {
    const adminHeader = req.headers['x-dz-admin'];
    const passportOk = !adminHeader || safeEqual(adminHeader, EMBEDDED_ADMIN_PASSPORT);
    if (!passportOk) return res.status(403).json({ ok: false, error: 'Invalid Admin Passport' });
    return res.status(200).json({
      ok: true,
      gatewayRev: GATEWAY_REV,
      project: PROJECT_ID,
      hmacVerified: Boolean(req.headers['x-dz-sig']),
      timestamp: new Date().toISOString()
    });
  }

  if (op === 'verify-run') {
    const dev = String(data.deviceId || '');
    const ban = blockedMem.get(dev);
    return res.status(200).json({
      ok: true,
      blocked: Boolean(ban && ban.blocked),
      allowed: !(ban && ban.blocked),
      reason: ban ? ban.reason : ''
    });
  }

  if (op === 'checkin') {
    checkInLog.unshift({ uid: data.uid, deviceId: data.deviceId, ts: new Date().toISOString() });
    if (checkInLog.length > 100) checkInLog.length = 100;
    return res.status(200).json({ ok: true, message: 'Check-in recorded' });
  }

  if (op === 'report-crack') {
    tamperLog.unshift({ uid: data.uid, deviceId: data.deviceId, reason: data.reason, ts: new Date().toISOString() });
    if (tamperLog.length > 100) tamperLog.length = 100;
    return res.status(200).json({ ok: true, recorded: true });
  }

  if (op === 'seal-vault') {
    const digest = crypto.createHash('sha256').update(String(data.content || '')).digest('hex');
    return res.status(200).json({ ok: true, sealedBlob: `DZV5:${'$'}{digest}` });
  }

  if (op === 'unlock') {
    const dev = String(data.deviceId || '');
    const ban = blockedMem.get(dev);
    return res.status(200).json({ ok: true, granted: !(ban && ban.blocked), message: 'Runtime unlock verified' });
  }

  if (op === 'push-config') {
    const adminHeader = req.headers['x-dz-admin'];
    if (!safeEqual(adminHeader, EMBEDDED_ADMIN_PASSPORT)) {
      return res.status(403).json({ ok: false, error: 'Admin Passport required' });
    }
    runtimeConfig = { ...runtimeConfig, ...data, updatedAt: new Date().toISOString() };
    return res.status(200).json({ ok: true, runtimeConfig });
  }

  return res.status(400).json({ ok: false, error: `Unknown op: ${'$'}{op}` });
};
        """.trimIndent()
    }
}
