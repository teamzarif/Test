package com.example.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONObject
import java.io.File

data class ParsedGoogleServices(
    val projectId: String,
    val projectNumber: String,
    val storageBucket: String,
    val mobilesdkAppId: String,
    val apiKey: String,
    val webClientId: String,
) {
    fun toFirebaseOptions(): FirebaseOptions {
        val builder = FirebaseOptions.Builder()
            .setApiKey(apiKey)
            .setApplicationId(mobilesdkAppId)
            .setProjectId(projectId)
        if (projectNumber.isNotBlank()) {
            builder.setGcmSenderId(projectNumber)
        }
        if (storageBucket.isNotBlank()) {
            builder.setStorageBucket(storageBucket)
        }
        return builder.build()
    }
}

object FirebaseRuntimeConfig {

    private const val RUNTIME_CONFIG_FILENAME = "dz_runtime_google_services.json"

    @Volatile
    private var cachedWebClientId: String = ""

    fun parseGoogleServicesJson(rawJson: String, packageName: String): ParsedGoogleServices {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "google-services.json content is empty." }

        val root = JSONObject(trimmed)
        val projectInfo = root.optJSONObject("project_info")
            ?: throw IllegalArgumentException("Missing 'project_info' in google-services.json.")

        val projectId = projectInfo.optString("project_id").trim()
        val projectNumber = projectInfo.optString("project_number").trim()
        val storageBucket = projectInfo.optString("storage_bucket").trim()

        require(projectId.isNotEmpty()) { "Missing 'project_info.project_id'." }

        val clients = root.optJSONArray("client")
            ?: throw IllegalArgumentException("Missing 'client' array in google-services.json.")
        require(clients.length() > 0) { "No Android client entries found in google-services.json." }

        var selectedClient: JSONObject? = null
        for (i in 0 until clients.length()) {
            val candidate = clients.optJSONObject(i) ?: continue
            val pkg = candidate.optJSONObject("client_info")
                ?.optJSONObject("android_client_info")
                ?.optString("package_name")
                ?.trim()
                .orEmpty()
            if (pkg == packageName) {
                selectedClient = candidate
                break
            }
        }
        if (selectedClient == null) {
            selectedClient = clients.optJSONObject(0)
                ?: throw IllegalArgumentException("Invalid client entry in google-services.json.")
        }

        val clientInfo = selectedClient.optJSONObject("client_info")
            ?: throw IllegalArgumentException("Missing 'client_info' in google-services.json.")
        val mobilesdkAppId = clientInfo.optString("mobilesdk_app_id").trim()
        require(mobilesdkAppId.isNotEmpty()) { "Missing 'mobilesdk_app_id' in google-services.json." }

        val apiKeys = selectedClient.optJSONArray("api_key")
        val apiKey = apiKeys?.optJSONObject(0)?.optString("current_key")?.trim().orEmpty()
        require(apiKey.isNotEmpty()) { "Missing 'api_key[0].current_key' in google-services.json." }

        var webClientId = ""
        val oauthClients = selectedClient.optJSONArray("oauth_client")
        if (oauthClients != null) {
            for (i in 0 until oauthClients.length()) {
                val entry = oauthClients.optJSONObject(i) ?: continue
                if (entry.optInt("client_type") == 3) {
                    webClientId = entry.optString("client_id").trim()
                    if (webClientId.isNotEmpty()) break
                }
            }
        }

        if (webClientId.isEmpty()) {
            val otherClients = selectedClient.optJSONObject("services")
                ?.optJSONObject("appinvite_service")
                ?.optJSONArray("other_platform_oauth_client")
            if (otherClients != null) {
                for (i in 0 until otherClients.length()) {
                    val entry = otherClients.optJSONObject(i) ?: continue
                    if (entry.optInt("client_type") == 3) {
                        webClientId = entry.optString("client_id").trim()
                        if (webClientId.isNotEmpty()) break
                    }
                }
            }
        }

        return ParsedGoogleServices(
            projectId = projectId,
            projectNumber = projectNumber,
            storageBucket = storageBucket,
            mobilesdkAppId = mobilesdkAppId,
            apiKey = apiKey,
            webClientId = webClientId,
        )
    }

    fun ensureFirebaseInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            return true
        }
        val fromResources = runCatching { FirebaseApp.initializeApp(appContext) != null }.getOrDefault(false)
        if (fromResources) {
            return true
        }
        val savedFile = File(appContext.filesDir, RUNTIME_CONFIG_FILENAME)
        if (!savedFile.exists()) {
            return false
        }
        return runCatching {
            val raw = savedFile.readText(Charsets.UTF_8)
            val parsed = parseGoogleServicesJson(raw, appContext.packageName)
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext, parsed.toFirebaseOptions())
            }
            if (parsed.webClientId.isNotEmpty()) {
                cachedWebClientId = parsed.webClientId
            }
            FirebaseApp.getApps(appContext).isNotEmpty()
        }.getOrDefault(false)
    }

    fun importAndInitialize(context: Context, rawJson: String): Result<ParsedGoogleServices> {
        val appContext = context.applicationContext
        return runCatching {
            val parsed = parseGoogleServicesJson(rawJson, appContext.packageName)
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext, parsed.toFirebaseOptions())
            }
            if (parsed.webClientId.isNotEmpty()) {
                cachedWebClientId = parsed.webClientId
            }
            File(appContext.filesDir, RUNTIME_CONFIG_FILENAME).writeText(rawJson.trim(), Charsets.UTF_8)
            parsed
        }
    }

    fun getRuntimeWebClientId(context: Context): String {
        if (cachedWebClientId.isNotEmpty()) return cachedWebClientId
        val appContext = context.applicationContext
        val savedFile = File(appContext.filesDir, RUNTIME_CONFIG_FILENAME)
        if (!savedFile.exists()) return ""
        return runCatching {
            val parsed = parseGoogleServicesJson(savedFile.readText(Charsets.UTF_8), appContext.packageName)
            cachedWebClientId = parsed.webClientId
            parsed.webClientId
        }.getOrDefault("")
    }
}
