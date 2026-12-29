package scenes

import Scene

/** One line per area. */
val registry: List<() -> List<Scene>> = listOf(
    ::openingScenes, ::authScenes, ::kitScenes,
    ::authScenes, ::kitScenes,
    ::authMoreScenes,
    ::homeScenes, ::servicesScenes,
    ::commonScenes,
    ::billingScenes,
    ::accountScenes,
    ::commonScenes,
    ::supportScenes, ::notificationsScenes,
    ::hostingScenes, ::emailScenes,
    ::domainScenes,
    ::vpsScenes,
    ::vpsScenes, ::vpsMoreScenes,
)
