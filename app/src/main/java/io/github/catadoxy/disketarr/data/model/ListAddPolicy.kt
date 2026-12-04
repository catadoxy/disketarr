package io.github.catadoxy.disketarr.data.model

/**
 * Identity of a search hit while it is being added to a list.
 *
 * A title can be tracked in more than one library, so the library is part of the
 * key: the TV and Anime copies of a show are different list entries.
 */
fun SearchResult.listAddKey(): String =
    "$source|$mediaType|$mediaId|${libraryMediaType.orEmpty()}"

/**
 * The item type to name on `PUT /media/{media_type}/{source}/{id}/lists/{id}/`.
 *
 * Floppy's search calls a TMDB anime "anime", but its item is a `tv` item filed
 * in the Anime library. The list route validates `source` against `media_type`
 * and rejects `media_type=anime&source=tmdb`, so the request has to use `tv`.
 * A season or episode search hit is likewise addressed through `tv`.
 */
fun SearchResult.listAddMediaType(): String = when (mediaType.lowercase()) {
    "season", "episode" -> "tv"
    "anime" -> if (source.equals("mal", ignoreCase = true)) "anime" else "tv"
    else -> mediaType.lowercase()
}

/**
 * The library to name on a list write.
 *
 * A tracked search hit already says which copy Floppy knows. Otherwise the
 * library the user searched in picks the copy for a TMDB anime or a movie.
 * Floppy has no library selector for manga, games, books and the other
 * catalogues, so those requests leave `library_media_type` off.
 */
fun SearchResult.listAddLibrary(searchedLibrary: String?): String? {
    val tracked = libraryMediaType?.lowercase()?.takeIf { it in ADDABLE_LIBRARIES }
    if (tracked != null) return tracked
    return when (searchedLibrary?.lowercase()) {
        LibraryType.ANIME, LibraryType.MOVIE -> searchedLibrary.lowercase()
        else -> null
    }
}

/** True when the list write can be built from this search hit. */
fun SearchResult.canAddToList(): Boolean =
    source.isNotBlank() && mediaId.isNotBlank() && listAddMediaType().isNotBlank()

private val ADDABLE_LIBRARIES = setOf(
    LibraryType.TV,
    LibraryType.ANIME,
    LibraryType.MOVIE,
)
