package scenes

import Scene

/** One line per area. */
val registry: List<() -> List<Scene>> = listOf(
    ::openingScenes, ::authScenes, ::authMoreScenes,
    ::homeScenes, ::servicesScenes,
    ::vpsScenes, ::vpsMoreScenes,
    ::hostingScenes, ::domainScenes, ::emailScenes,
    ::billingScenes, ::supportScenes, ::notificationsScenes,
    ::accountScenes, ::commonScenes,
)
