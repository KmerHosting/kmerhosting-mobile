package com.kmerhosting.app.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.common.WhenBackOnline
import com.kmerhosting.app.ui.common.rememberAction
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.NotificationsRoute
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.notifications.EventFilter
import com.kmerhosting.shared.notifications.NotificationsStore
import com.kmerhosting.shared.notifications.notifications
import kotlinx.coroutines.launch

/** Screens of this area. */
@Composable
fun NotificationsGraph(route: NotificationsRoute) {
    val kmer = LocalKmer.current
    val user = kmer.sessions.session?.userId ?: return
    Notifications(remember(kmer, user) { kmer.notifications.apply { follow(user) } })
}

@Composable
private fun Notifications(store: NotificationsStore) {
    val state by store.state.collectAsState()
    val account = accountState().data
    val services = account?.summary?.services.orEmpty()
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(EventFilter.All) }
    var selected by remember { mutableStateOf<Set<String>?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val unread = filter == EventFilter.Unread
    LaunchedEffect(store, unread) { store.refresh(unread, keepOlder = true) }
    WhenBackOnline { store.refresh(unread, keepOlder = true) }

    val feed = if (unread) state.unread else state.all
    // The other filters work on the lines already here, and older pages come until the screen is full.
    val shown = feed.events?.filter { filter.accepts(it, services) }
    val searching = shown?.isEmpty() == true && feed.hasMore && feed.error == null
    LaunchedEffect(searching, feed.events?.size) { if (searching) store.more(unread) }

    val read = rememberAction {
        val chosen = selected
        selected = null
        if (chosen != null) store.markRead(chosen) else store.markAllRead()
    }
    val delete = rememberAction {
        store.delete(selected.orEmpty())
        confirming = false
        selected = null
    }
    OnBack(selected != null) { selected = null }
    val offline = feed.error?.offline == true || !LocalPlatform.current.isOnline()
    NotificationsScreen(
        NotificationsView(
            shown.takeUnless { searching }, filter, feed.error != null && !feed.loading, services, selected, confirming, delete.busy,
            feed.loading, feed.hasMore && feed.error == null, account?.savedAt.takeIf { offline && shown != null },
        ),
        NotificationsActions(
            onFilter = { filter = it },
            onOpen = { event ->
                scope.launch {
                    try {
                        store.markRead(listOf(event.id))
                    } catch (_: ApiError) {
                        // The session ended: the sign-in page is already on its way.
                    }
                }
                event.target?.let(nav::openTarget)
            },
            onSelect = { event ->
                val now = selected.orEmpty()
                selected = (if (event.id in now) now - event.id else now + event.id).ifEmpty { null }
            },
            onEndSelection = { selected = null },
            onRead = { read() },
            onConfirm = { confirming = it },
            onDelete = { delete() },
            onRetry = { scope.launch { store.refresh(unread) } },
            onMore = { scope.launch { store.more(unread) } },
        ),
    )
}
