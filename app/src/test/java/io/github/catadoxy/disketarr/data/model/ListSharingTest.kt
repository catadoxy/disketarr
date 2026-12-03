package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class ListSharingTest {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun collaborators_include_the_owner() {
        val response = moshi.adapter(ListCollaboratorsResponse::class.java)
            .fromJson("""{"owner":"Doxy","collaborators":["Alex"]}""")

        assertEquals("Doxy", response?.owner)
        assertEquals(listOf("Alex"), response?.collaborators)
    }

    @Test
    fun viewers_parse_from_the_viewer_endpoint() {
        val response = moshi.adapter(ListViewersResponse::class.java)
            .fromJson("""{"viewers":["Doxy","Alex"]}""")

        assertEquals(listOf("Doxy", "Alex"), response?.viewers)
    }

    @Test
    fun the_put_body_uses_the_usernames_key() {
        val body = moshi.adapter(ListUsernamesRequest::class.java)
            .toJson(ListUsernamesRequest(listOf("Doxy")))

        assertEquals("""{"usernames":["Doxy"]}""", body)
    }
}
