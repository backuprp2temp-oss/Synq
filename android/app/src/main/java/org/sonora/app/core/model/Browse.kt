@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** One category in the provider's browse page. */
@Serializable
data class MusicGenre(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("genre_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    val cover: String? = null,
)

/** One browse category and the shelves it holds. */
@Serializable
data class GenreDetail(
    @Serializable(with = FlexibleIdSerializer::class)
    @JsonNames("genre_id")
    val id: String? = null,
    @JsonNames("title")
    val name: String = "",
    val cover: String? = null,
    val featured: List<HomeItem> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
)
