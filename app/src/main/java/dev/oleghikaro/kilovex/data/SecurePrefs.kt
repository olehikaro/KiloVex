package dev.oleghikaro.kilovex.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class UserProfile(
    val weightKg: Double = 80.0,
    val goal: String = "Гипертрофия",
    val experience: String = "Средний",
    val injuries: String = ""
)

data class ReminderSettings(
    val enabled: Boolean = false,
    val daysMask: Int = 0b0010101, // Mon=1, Wed=4, Fri=16 (bit 0 = Mon .. bit 6 = Sun)
    val hour: Int = 18,
    val minute: Int = 0,
    val smartNudgeDays: Int = 3
)

class SecurePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("kilovex_prefs", Context.MODE_PRIVATE)

    private val _geminiModel = MutableStateFlow(prefs.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL)
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _defaultRestSec = MutableStateFlow(prefs.getInt(KEY_REST_SEC, 90))
    val defaultRestSec: StateFlow<Int> = _defaultRestSec.asStateFlow()

    private val _hasApiKey = MutableStateFlow(getApiKey().isNotBlank())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private val _reminders = MutableStateFlow(loadReminders())
    val reminders: StateFlow<ReminderSettings> = _reminders.asStateFlow()

    private val _useLbs = MutableStateFlow(prefs.getBoolean(KEY_USE_LBS, false))
    val useLbs: StateFlow<Boolean> = _useLbs.asStateFlow()

    private val _bodyGender = MutableStateFlow(prefs.getString(KEY_BODY_GENDER, "male") ?: "male")
    val bodyGender: StateFlow<String> = _bodyGender.asStateFlow()

    fun setApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_API_ENCRYPTED).apply()
            _hasApiKey.value = false
            return
        }
        val encrypted = encrypt(trimmed)
        prefs.edit().putString(KEY_API_ENCRYPTED, encrypted).apply()
        _hasApiKey.value = true
    }

    fun getApiKey(): String {
        val encoded = prefs.getString(KEY_API_ENCRYPTED, null) ?: return ""
        return runCatching { decrypt(encoded) }.getOrDefault("")
    }

    fun setGeminiModel(model: String) {
        val m = model.trim().ifEmpty { DEFAULT_MODEL }
        prefs.edit().putString(KEY_MODEL, m).apply()
        _geminiModel.value = m
    }

    fun setDefaultRestSec(seconds: Int) {
        val s = seconds.coerceIn(15, 600)
        prefs.edit().putInt(KEY_REST_SEC, s).apply()
        _defaultRestSec.value = s
    }

    fun saveProfile(profile: UserProfile) {
        prefs.edit()
            .putFloat(KEY_WEIGHT, profile.weightKg.toFloat())
            .putString(KEY_GOAL, profile.goal)
            .putString(KEY_EXPERIENCE, profile.experience)
            .putString(KEY_INJURIES, profile.injuries)
            .apply()
        _profile.value = profile
    }

    fun saveReminders(settings: ReminderSettings) {
        prefs.edit()
            .putBoolean(KEY_REM_ENABLED, settings.enabled)
            .putInt(KEY_REM_DAYS, settings.daysMask)
            .putInt(KEY_REM_HOUR, settings.hour)
            .putInt(KEY_REM_MINUTE, settings.minute)
            .putInt(KEY_REM_NUDGE, settings.smartNudgeDays)
            .apply()
        _reminders.value = settings
    }

    fun getLastReminderDayKey(): String = prefs.getString(KEY_LAST_REM_DAY, "") ?: ""
    fun setLastReminderDayKey(key: String) = prefs.edit().putString(KEY_LAST_REM_DAY, key).apply()

    fun didCleanStarterTemplates(): Boolean = prefs.getBoolean(KEY_CLEANED_STARTERS, false)
    fun markStarterTemplatesCleaned() = prefs.edit().putBoolean(KEY_CLEANED_STARTERS, true).apply()

    fun didSanitizeCheatData(): Boolean = prefs.getBoolean(KEY_SANITIZED_CHEAT, false)
    fun markSanitizedCheatData() = prefs.edit().putBoolean(KEY_SANITIZED_CHEAT, true).apply()

    fun didFixAiEquipment(): Boolean = prefs.getBoolean(KEY_FIXED_AI_EQUIPMENT, false)
    fun markAiEquipmentFixed() = prefs.edit().putBoolean(KEY_FIXED_AI_EQUIPMENT, true).apply()

    fun didRecomputePrs(): Boolean = prefs.getBoolean(KEY_RECOMPUTED_PRS, false)
    fun markPrsRecomputed() = prefs.edit().putBoolean(KEY_RECOMPUTED_PRS, true).apply()

    fun didAskTimerNotifications(): Boolean = prefs.getBoolean(KEY_ASKED_TIMER_NOTIF, false)
    fun markAskedTimerNotifications() = prefs.edit().putBoolean(KEY_ASKED_TIMER_NOTIF, true).apply()

    /** Exercise order chosen by drag-and-drop in the active workout; survives tab switches and restarts. */
    fun getActiveExerciseOrder(sessionId: Long): List<Long> {
        if (prefs.getLong(KEY_ORDER_SESSION, -1L) != sessionId) return emptyList()
        return prefs.getString(KEY_ORDER_IDS, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
    }

    fun saveActiveExerciseOrder(sessionId: Long, exerciseIds: List<Long>) {
        prefs.edit()
            .putLong(KEY_ORDER_SESSION, sessionId)
            .putString(KEY_ORDER_IDS, exerciseIds.joinToString(","))
            .apply()
    }

    fun setUseLbs(useLbs: Boolean) {
        prefs.edit().putBoolean(KEY_USE_LBS, useLbs).apply()
        _useLbs.value = useLbs
    }

    fun setBodyGender(gender: String) {
        val norm = if (gender == "female") "female" else "male"
        prefs.edit().putString(KEY_BODY_GENDER, norm).apply()
        _bodyGender.value = norm
    }

    private fun loadProfile() = UserProfile(
        weightKg = prefs.getFloat(KEY_WEIGHT, 80f).toDouble(),
        goal = prefs.getString(KEY_GOAL, "Гипертрофия") ?: "Гипертрофия",
        experience = prefs.getString(KEY_EXPERIENCE, "Средний") ?: "Средний",
        injuries = prefs.getString(KEY_INJURIES, "") ?: ""
    )

    private fun loadReminders() = ReminderSettings(
        enabled = prefs.getBoolean(KEY_REM_ENABLED, false),
        daysMask = prefs.getInt(KEY_REM_DAYS, 0b0010101),
        hour = prefs.getInt(KEY_REM_HOUR, 18),
        minute = prefs.getInt(KEY_REM_MINUTE, 0),
        smartNudgeDays = prefs.getInt(KEY_REM_NUDGE, 3)
    )

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "kilovex_gemini_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        const val DEFAULT_MODEL = "auto"

        private const val KEY_API_ENCRYPTED = "api_key_enc"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_REST_SEC = "default_rest_sec"
        private const val KEY_WEIGHT = "profile_weight"
        private const val KEY_GOAL = "profile_goal"
        private const val KEY_EXPERIENCE = "profile_exp"
        private const val KEY_INJURIES = "profile_injuries"
        private const val KEY_REM_ENABLED = "rem_enabled"
        private const val KEY_REM_DAYS = "rem_days"
        private const val KEY_REM_HOUR = "rem_hour"
        private const val KEY_REM_MINUTE = "rem_minute"
        private const val KEY_REM_NUDGE = "rem_nudge_days"
        private const val KEY_LAST_REM_DAY = "last_rem_day"
        private const val KEY_CLEANED_STARTERS = "cleaned_starters_v1"
        private const val KEY_SANITIZED_CHEAT = "sanitized_cheat_v1"
        private const val KEY_FIXED_AI_EQUIPMENT = "fixed_ai_equipment_v1"
        private const val KEY_RECOMPUTED_PRS = "recomputed_prs_v1"
        private const val KEY_ASKED_TIMER_NOTIF = "asked_timer_notif_v1"
        private const val KEY_ORDER_SESSION = "active_order_session"
        private const val KEY_ORDER_IDS = "active_order_ids"
        private const val KEY_USE_LBS = "use_lbs"
        private const val KEY_BODY_GENDER = "body_gender"
    }
}
