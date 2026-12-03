package io.github.catadoxy.disketarr.viewmodel

import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class SharingErrorMessageTest {

    @Test
    fun names_the_missing_usernames() {
        val message = sharingErrorMessage(
            httpError(
                404,
                """{"detail":"Unknown usernames.","missing":["Doxy","Alex"]}""",
            ),
        )

        assertTrue(message.contains("Doxy"))
        assertTrue(message.contains("Alex"))
        assertTrue(message.contains("Unknown"))
    }

    @Test
    fun explains_a_permission_failure() {
        assertTrue(
            sharingErrorMessage(httpError(403, ""))
                .contains("do not have permission"),
        )
    }

    @Test
    fun explains_a_network_failure() {
        assertTrue(
            sharingErrorMessage(IOException("timeout"))
                .contains("Could not reach the server"),
        )
    }

    private fun httpError(code: Int, body: String): HttpException =
        HttpException(Response.error<Unit>(code, body.toResponseBody(null)))
}
