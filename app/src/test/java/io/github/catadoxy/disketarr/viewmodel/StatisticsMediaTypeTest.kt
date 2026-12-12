package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.StatisticsOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The media-type filter asks Floppy for a scoped payload only when exactly
 * one type is visible (Floppy v26.12.10+); every other selection stays on the
 * unscoped request plus client-side hiding.
 */
class StatisticsMediaTypeTest {

    private fun typeStats(type: String) = StatisticsOverview.TypeStats(type = type, label = type)

    private fun state(
        available: List<String>,
        overviewTypes: List<String> = available,
        hidden: Set<String> = emptySet(),
    ) = StatisticsUiState(
        overview = StatisticsOverview(types = overviewTypes.map { typeStats(it) }),
        availableTypes = available.map { typeStats(it) },
        hiddenTypes = hidden,
    )

    @Test
    fun all_types_visible_means_unscoped() {
        assertNull(state(listOf("tv", "movie", "anime")).serverMediaType)
    }

    @Test
    fun one_visible_type_is_the_scoped_request() {
        val state = state(listOf("tv", "movie", "anime"), hidden = setOf("tv", "anime"))
        assertEquals("movie", state.serverMediaType)
    }

    @Test
    fun two_visible_types_stay_unscoped() {
        val state = state(listOf("tv", "movie", "anime"), hidden = setOf("anime"))
        assertNull(state.serverMediaType)
    }

    @Test
    fun derivation_survives_a_scoped_payload() {
        // After the scoped fetch the overview only carries the selected type;
        // the available list is what keeps the derivation (and the filter
        // menu) honest.
        val scoped = state(
            available = listOf("tv", "movie", "anime"),
            overviewTypes = listOf("movie"),
            hidden = setOf("tv", "anime"),
        )
        assertEquals("movie", scoped.serverMediaType)

        val unhidden = scoped.copy(hiddenTypes = setOf("anime"))
        assertNull(unhidden.serverMediaType)
    }

    @Test
    fun nothing_loaded_yet_means_unscoped() {
        assertNull(StatisticsUiState().serverMediaType)
    }
}
