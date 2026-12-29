package com.example.ridealert.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.ridealert.BuildConfig
import com.example.ridealert.data.DriverProfile
import com.google.gson.Gson
import java.security.KeyStore
import java.util.UUID

/**
 * Keystore-backed session storage.
 * Fails closed without falling back to plaintext SharedPreferences (OWASP MASVS-STORAGE-1).
 */
class SessionManager(context: Context) {

    private val sharedPreferences: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            buildEncryptedPrefs(context)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w("SessionManager", "EncryptedSharedPreferences corrupt; resetting secure store", e)
            resetCorruptStore(context)
            buildEncryptedPrefs(context)
        }
    }

    private fun resetCorruptStore(context: Context) {
        try {
            context.deleteSharedPreferences(PREFS_NAME)
        } catch (_: Exception) {
        }
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                ks.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
        } catch (_: Exception) {
        }
    }

    private fun buildEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveAuthToken(token: String) {
        sharedPreferences.edit().putString(KEY_ACCESS_TOKEN, token).apply()
    }

    fun getAuthToken(): String? = sharedPreferences.getString(KEY_ACCESS_TOKEN, null)

    fun saveRefreshToken(token: String) {
        sharedPreferences.edit().putString(KEY_REFRESH_TOKEN, token).apply()
    }

    fun getRefreshToken(): String? = sharedPreferences.getString(KEY_REFRESH_TOKEN, null)

    fun saveDriverId(driverId: String) {
        sharedPreferences.edit().putString(KEY_DRIVER_ID, driverId).apply()
    }

    fun getDriverId(): String? = sharedPreferences.getString(KEY_DRIVER_ID, null)

    fun saveEmployeeCode(code: String) {
        sharedPreferences.edit().putString(KEY_EMPLOYEE_CODE, code).apply()
    }

    fun getEmployeeCode(): String? = sharedPreferences.getString(KEY_EMPLOYEE_CODE, null)

    fun saveCachedProfile(profile: DriverProfile) {
        sharedPreferences.edit().putString(KEY_CACHED_PROFILE, gson.toJson(profile)).apply()
    }

    fun getCachedProfile(): DriverProfile? {
        val raw = sharedPreferences.getString(KEY_CACHED_PROFILE, null) ?: return null
        return try {
            gson.fromJson(raw, DriverProfile::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun getOrCreateDeviceIdentifier(): String {
        val existing = sharedPreferences.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        sharedPreferences.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun hasActiveSession(): Boolean = !getAuthToken().isNullOrBlank() && !getDriverId().isNullOrBlank()

    fun clearSession() {
        val deviceId = getOrCreateDeviceIdentifier()
        sharedPreferences.edit().clear().putString(KEY_DEVICE_ID, deviceId).commit()
    }

    companion object {
        private const val PREFS_NAME = "ridealert_secure_prefs"
        private const val KEY_ACCESS_TOKEN = "auth_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_DRIVER_ID = "driver_id"
        private const val KEY_EMPLOYEE_CODE = "employee_code"
        private const val KEY_CACHED_PROFILE = "cached_profile"
        private const val KEY_DEVICE_ID = "device_identifier"
        private val gson = Gson()
    }
}
