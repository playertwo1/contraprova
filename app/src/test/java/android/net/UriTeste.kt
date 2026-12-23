package android.net

import android.os.Parcel

/** Stub leve de Uri para testes unitários JVM sem Robolectric. */
internal class UriTeste(
    private val valor: String,
) : Uri() {
    override fun isHierarchical(): Boolean = true

    override fun isRelative(): Boolean = false

    override fun getScheme(): String? = null

    override fun getSchemeSpecificPart(): String? = null

    override fun getEncodedSchemeSpecificPart(): String? = null

    override fun getAuthority(): String? = null

    override fun getEncodedAuthority(): String? = null

    override fun getUserInfo(): String? = null

    override fun getEncodedUserInfo(): String? = null

    override fun getHost(): String? = null

    override fun getPort(): Int = -1

    override fun getPath(): String? = null

    override fun getEncodedPath(): String? = null

    override fun getQuery(): String? = null

    override fun getEncodedQuery(): String? = null

    override fun getFragment(): String? = null

    override fun getEncodedFragment(): String? = null

    override fun getPathSegments(): MutableList<String> = mutableListOf()

    override fun getLastPathSegment(): String? = null

    override fun toString(): String = valor

    override fun buildUpon(): Builder = throw UnsupportedOperationException()

    override fun describeContents(): Int = 0

    override fun writeToParcel(
        dest: Parcel,
        flags: Int,
    ) = Unit

    override fun equals(other: Any?): Boolean = other is UriTeste && valor == other.valor

    override fun hashCode(): Int = valor.hashCode()
}
