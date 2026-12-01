package io.github.catadoxy.disketarr.viewmodel

import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class ListErrorMessageTest {

    @Test
    fun names_the_read_scope_on_403() {
        val message = listErrorMessage(httpError(403), write = false)

        assertTrue(message.contains("lists:read"))
        assertTrue(message.contains("Floppy Settings"))
    }

    @Test
    fun names_the_write_scope_on_403() {
        val message = listErrorMessage(httpError(403), write = true)

        assertTrue(message.contains("lists:write"))
        assertTrue(message.contains("Floppy Settings"))
    }

    @Test
    fun explains_a_deleted_list() {
        assertEquals("That list no longer exists.", listErrorMessage(httpError(404), write = false))
    }

    @Test
    fun explains_a_missing_list_or_title_for_membership_changes() {
        assertEquals(
            "That title or list no longer exists on Floppy.",
            listErrorMessage(httpError(404), write = true, membership = true),
        )
    }

    @Test
    fun explains_a_network_failure() {
        val message = listErrorMessage(IOException("timeout"), write = false)

        assertTrue(message.contains("Could not reach the server"))
    }

    private fun httpError(code: Int): HttpException =
        HttpException(Response.error<Unit>(code, "".toResponseBody(null)))
}
