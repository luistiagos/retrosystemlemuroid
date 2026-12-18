package com.swordfish.lemuroid.app.shared.conta

import android.content.SharedPreferences

/** SharedPreferences em memória para os testes da conta (o projeto não usa Robolectric). */
class FakePrefs(val valores: MutableMap<String, Any?> = mutableMapOf()) : SharedPreferences {
    override fun getAll(): MutableMap<String, *> = valores

    override fun getString(
        key: String?,
        defValue: String?,
    ): String? = valores[key] as String? ?: defValue

    override fun getStringSet(
        key: String?,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return valores[key] as MutableSet<String>? ?: defValues
    }

    override fun getInt(
        key: String?,
        defValue: Int,
    ): Int = valores[key] as Int? ?: defValue

    override fun getLong(
        key: String?,
        defValue: Long,
    ): Long = valores[key] as Long? ?: defValue

    override fun getFloat(
        key: String?,
        defValue: Float,
    ): Float = valores[key] as Float? ?: defValue

    override fun getBoolean(
        key: String?,
        defValue: Boolean,
    ): Boolean = valores[key] as Boolean? ?: defValue

    override fun contains(key: String?): Boolean = valores.containsKey(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val mudancas = mutableMapOf<String, Any?>()
        private val remover = mutableSetOf<String>()
        private var limpar = false

        override fun putString(
            key: String,
            value: String?,
        ) = apply { mudancas[key] = value }

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ) = apply { mudancas[key] = values }

        override fun putInt(
            key: String,
            value: Int,
        ) = apply { mudancas[key] = value }

        override fun putLong(
            key: String,
            value: Long,
        ) = apply { mudancas[key] = value }

        override fun putFloat(
            key: String,
            value: Float,
        ) = apply { mudancas[key] = value }

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) = apply { mudancas[key] = value }

        override fun remove(key: String) = apply { remover += key }

        override fun clear() = apply { limpar = true }

        override fun commit(): Boolean {
            if (limpar) valores.clear()
            remover.forEach { valores.remove(it) }
            valores.putAll(mudancas)
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
