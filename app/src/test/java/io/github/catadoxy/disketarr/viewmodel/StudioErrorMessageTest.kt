package io.github.catadoxy.disketarr.viewmodel

import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class StudioErrorMessageTest {

    @Test
    fun names_the_catalog_scope_on_403() {
        val message = studioErrorMessage(httpError(403))

        assertTrue(message.contains("catalog:read"))
        assertTrue(message.contains("Floppy Settings"))
    }

    @Test
    fun explains_a_missing_studio() {
        assertTrue(studioErrorMessage(httpError(404)).contains("could not be found"))
    }

    @Test
    fun explains_a_provider_outage() {
        assertTrue(studioErrorMessage(httpError(502)).contains("currently unavailable"))
    }

    @Test
    fun explains_a_network_failure() {
        assertTrue(studioErrorMessage(IOException("timeout")).contains("Could not reach the server"))
    }

    private fun httpError(code: Int): HttpException =
        HttpException(Response.error<Unit>(code, "".toResponseBody(null)))
}
