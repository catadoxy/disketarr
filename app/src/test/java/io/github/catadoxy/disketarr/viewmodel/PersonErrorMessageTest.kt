package io.github.catadoxy.disketarr.viewmodel

import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class PersonErrorMessageTest {

    @Test
    fun names_the_catalog_scope_on_403() {
        val message = personErrorMessage(httpError(403))

        assertTrue(message.contains("catalog:read"))
        assertTrue(message.contains("Floppy Settings"))
    }

    @Test
    fun explains_a_source_without_person_pages() {
        assertTrue(personErrorMessage(httpError(400)).contains("source"))
    }

    @Test
    fun explains_a_provider_outage() {
        assertTrue(personErrorMessage(httpError(502)).contains("currently unavailable"))
    }

    @Test
    fun explains_a_network_failure() {
        assertTrue(
            personErrorMessage(IOException("timeout")).contains("Could not reach the server"),
        )
    }

    private fun httpError(code: Int): HttpException =
        HttpException(Response.error<Unit>(code, "".toResponseBody(null)))
}
