package com.kmerhosting.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** A screen, with what it needs to open. Data classes, so the same screen is never opened twice in a row. */
interface Route

enum class Tab { Home, Services, Support, Account }

/** One stack of screens per tab, like the approved plan. Back empties the stack, then returns to Home, then leaves. */
class Navigator(private val roots: Map<Tab, Route>) {
    var tab by mutableStateOf(Tab.Home)
        private set
    private val stacks = Tab.entries.associateWith { mutableStateListOf<Route>() }

    /** Direction of the last change, for the transition. */
    var forward by mutableStateOf(true)
        private set

    val current: Route get() = stacks.getValue(tab).lastOrNull() ?: roots.getValue(tab)
    val depth: Int get() = stacks.getValue(tab).size

    /** True while the sign-in, the lock or a message hides the tabs: Back must not change what is behind. */
    var covered by mutableStateOf(false)
    val canGoBack: Boolean get() = handlers.isNotEmpty() || (!covered && (depth > 0 || tab != Tab.Home))

    fun open(route: Route) {
        if (current == route) return
        forward = true
        stacks.getValue(tab).add(route)
    }

    /** Opens a screen in the tab it belongs to (from a notification, or from the home). */
    fun openIn(target: Tab, vararg routes: Route) {
        forward = true
        val stack = stacks.getValue(target)
        stack.clear()
        stack.addAll(routes)
        tab = target
    }

    /** Replaces the current screen: the finished step does not come back. */
    fun replace(route: Route) {
        forward = true
        val stack = stacks.getValue(tab)
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack.add(route)
    }

    /** Touching the tab that is already open returns to its first screen. */
    fun select(target: Tab) {
        if (target == tab) {
            forward = false
            stacks.getValue(tab).clear()
        } else tab = target
    }

    /** Back button or gesture. False when the app should be left. */
    fun back(): Boolean {
        handlers.lastOrNull()?.let {
            it()
            return true
        }
        return !covered && up()
    }

    /** Arrow of the title bar. */
    fun up(): Boolean {
        val stack = stacks.getValue(tab)
        forward = false
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else if (tab != Tab.Home) tab = Tab.Home else return false
        return true
    }

    /** Returns to the first screen of the tab (after a deletion, for example). */
    fun toRoot() {
        forward = false
        stacks.getValue(tab).clear()
    }

    fun reset() {
        stacks.values.forEach { it.clear() }
        tab = Tab.Home
    }

    internal val handlers = mutableStateListOf<() -> Unit>()
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }

/** Takes the Back button while [enabled]: closes a window, or asks before leaving a form. */
@Composable
fun OnBack(enabled: Boolean = true, action: () -> Unit) {
    val nav = LocalNavigator.current
    val latest by rememberUpdatedState(action)
    DisposableEffect(nav, enabled) {
        val handler = { latest() }
        if (enabled) nav.handlers.add(handler)
        onDispose { nav.handlers.remove(handler) }
    }
}
