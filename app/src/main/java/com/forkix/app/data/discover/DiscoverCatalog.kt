package com.forkix.app.data.discover

import kotlinx.serialization.Serializable

@Serializable
data class DiscoverCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val accentHex: String = "#A3E635",
    val appIds: List<String> = emptyList(),
)

@Serializable
data class DiscoverFeed(
    val collections: List<DiscoverCollection> = emptyList(),
    val recentlyAdded: List<String> = emptyList(),
)

object DiscoverCatalog {
    val FALLBACK = DiscoverFeed(
        collections = listOf(
            DiscoverCollection(
                id = "privacy",
                title = "Privacidad",
                subtitle = "Menos rastreadores y más control",
                accentHex = "#A3E635",
                appIds = listOf("rethink-app", "bitwarden", "aegis-authenticator", "brave", "signal-android", "proton-vpn"),
            ),
            DiscoverCollection(
                id = "music",
                title = "Música",
                subtitle = "Reproductores libres y clientes sin anuncios",
                accentHex = "#A3E635",
                appIds = listOf("metrolist", "outertune", "spotube", "auxio", "simpmusic", "antennapod"),
            ),
            DiscoverCollection(
                id = "productivity",
                title = "Productividad",
                subtitle = "Notas, tareas y archivos locales",
                accentHex = "#A3E635",
                appIds = listOf("tasks-org", "super-productivity", "nextcloud", "keepassdx", "fossify-contacts"),
            ),
            DiscoverCollection(
                id = "morphe",
                title = "Morphe",
                subtitle = "Apps parcheadas de la comunidad",
                accentHex = "#A3E635",
                appIds = listOf("youtube-revanced", "yt-music-revanced", "instagram-piko", "twitter-revanced"),
            ),
            DiscoverCollection(
                id = "perez",
                title = "Apps de Perez Systems",
                subtitle = "Herramientas propias de Perez Systems",
                accentHex = "#A3E635",
                appIds = listOf("plavia", "neblixvpn", "baterion", "todovisor", "blackblockads", "todoconvierte", "klarityhd"),
            ),
        ),
        recentlyAdded = emptyList(),
    )
}
