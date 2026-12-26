package contraprova.ia

import android.content.SharedPreferences

internal class FakeSharedPreferences(
    private val permitirCommit: Boolean = true,
) : SharedPreferences {
    val dados = linkedMapOf<String, String>()
    private val booleanos = linkedMapOf<String, Boolean>()
    var commits = 0

    override fun getAll(): MutableMap<String, *> = (dados + booleanos).toMutableMap()

    override fun getString(
        key: String?,
        defValue: String?,
    ): String? = dados[key] ?: defValue

    override fun getStringSet(
        key: String?,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? = defValues

    override fun getInt(
        key: String?,
        defValue: Int,
    ): Int = defValue

    override fun getLong(
        key: String?,
        defValue: Long,
    ): Long = defValue

    override fun getFloat(
        key: String?,
        defValue: Float,
    ): Float = defValue

    override fun getBoolean(
        key: String?,
        defValue: Boolean,
    ): Boolean = booleanos[key] ?: defValue

    override fun contains(key: String?): Boolean = dados.containsKey(key) || booleanos.containsKey(key)

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun edit(): SharedPreferences.Editor =
        object : SharedPreferences.Editor {
            private val pendentes = linkedMapOf<String, String?>()
            private val pendentesBooleanos = linkedMapOf<String, Boolean?>()
            private var limparTudo = false

            override fun putString(
                key: String?,
                value: String?,
            ): SharedPreferences.Editor =
                apply {
                    if (key != null) pendentes[key] = value
                }

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?,
            ): SharedPreferences.Editor = this

            override fun putInt(
                key: String?,
                value: Int,
            ): SharedPreferences.Editor = this

            override fun putLong(
                key: String?,
                value: Long,
            ): SharedPreferences.Editor = this

            override fun putFloat(
                key: String?,
                value: Float,
            ): SharedPreferences.Editor = this

            override fun putBoolean(
                key: String?,
                value: Boolean,
            ): SharedPreferences.Editor =
                apply {
                    if (key != null) pendentesBooleanos[key] = value
                }

            override fun remove(key: String?): SharedPreferences.Editor =
                apply {
                    if (key != null) {
                        pendentes[key] = null
                        pendentesBooleanos[key] = null
                    }
                }

            override fun clear(): SharedPreferences.Editor = apply { limparTudo = true }

            override fun commit(): Boolean {
                commits++
                if (!permitirCommit) return false
                if (limparTudo) {
                    dados.clear()
                    booleanos.clear()
                }
                pendentes.forEach { (k, v) ->
                    if (v == null) dados.remove(k) else dados[k] = v
                }
                pendentesBooleanos.forEach { (k, v) ->
                    if (v == null) booleanos.remove(k) else booleanos[k] = v
                }
                return true
            }

            override fun apply() {
                commit()
            }
        }
}
