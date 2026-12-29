package scenes

import Scene

/** One line per area. */
val registry: List<() -> List<Scene>> = listOf(
    ::authScenes, ::kitScenes,
    ::commonScenes,
    ::supportScenes, ::notificationsScenes,
)
