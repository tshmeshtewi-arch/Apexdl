package com.apexdl.app.data

import android.content.Context
import java.security.MessageDigest

/** Small settings store: download folder, language and the vault PIN. */
object Prefs {
    private const val FILE = "apex_settings"
    private const val K_FOLDER = "folder_uri"
    private const val K_LANG = "language"
    private const val K_PIN = "vault_pin"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun folderUri(ctx: Context): String? = sp(ctx).getString(K_FOLDER, null)

    fun setFolderUri(ctx: Context, value: String?) {
        val editor = sp(ctx).edit()
        if (value == null) editor.remove(K_FOLDER) else editor.putString(K_FOLDER, value)
        editor.apply()
    }

    /** "system", "en" or "ar". */
    fun language(ctx: Context): String = sp(ctx).getString(K_LANG, "system") ?: "system"

    fun setLanguage(ctx: Context, value: String) {
        sp(ctx).edit().putString(K_LANG, value).apply()
    }

    fun hasPin(ctx: Context): Boolean = sp(ctx).getString(K_PIN, null) != null

    fun setPin(ctx: Context, pin: String) {
        sp(ctx).edit().putString(K_PIN, hash(pin)).apply()
    }

    fun checkPin(ctx: Context, pin: String): Boolean = sp(ctx).getString(K_PIN, null) == hash(pin)

    private fun hash(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(("apexdl:" + pin).toByteArray())
        return bytes.joinToString("") { b -> "%02x".format(b) }
    }
}
