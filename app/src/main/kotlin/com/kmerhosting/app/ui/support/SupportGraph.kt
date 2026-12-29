package com.kmerhosting.app.ui.support

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.MessagePadding
import com.kmerhosting.app.ui.common.WhenBackOnline
import com.kmerhosting.app.ui.common.errorText
import com.kmerhosting.app.ui.common.rememberAction
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TabTitle
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.notifications.notifications
import com.kmerhosting.shared.support.Attachment
import com.kmerhosting.shared.support.SupportLimits
import com.kmerhosting.shared.support.SupportState
import com.kmerhosting.shared.support.SupportStore
import com.kmerhosting.shared.support.TicketFilter
import com.kmerhosting.shared.support.Upload
import com.kmerhosting.shared.support.support
import kotlinx.coroutines.launch

data class Submitted(val id: String, val reference: String) : SupportRoute

/** Screens of this area. */
@Composable
fun SupportGraph(route: SupportRoute) {
    val account = accountState()
    if (!account.may(Permission.Support)) return SupportPrivate(account.open?.let { it.name.ifBlank { it.email } }.orEmpty())
    val store = supportStore()
    when (route) {
        SupportRoute.Tickets -> Tickets(store)
        is SupportRoute.New -> NewTicket(store, route.serviceId)
        is Submitted -> {
            val nav = LocalNavigator.current
            SubmittedScreen(route.reference) { nav.replace(SupportRoute.Ticket(route.id)) }
        }
        is SupportRoute.Ticket -> Conversation(store, route.id)
    }
}

/** The store, on the requests of the account that is open. */
@Composable
private fun supportStore(): SupportStore {
    val kmer = LocalKmer.current
    val owner = accountState().open?.id ?: "own-${kmer.sessions.session?.userId}"
    return remember(kmer, owner) { kmer.support.apply { follow(owner) } }
}

/** The role on this account does not include support. */
@Composable
fun SupportPrivate(account: String) = Page({ TabTitle(t("Support")) }, Tab.Support, MessagePadding) {
    Empty(Carbon.Locked, t("Support is private"), t("Your role on {0} does not include support. Ask the owner for more access.", account), Modifier.weight(1f))
}

@Composable
private fun offlineSince(state: SupportState): Long? =
    state.savedAt.takeIf { it > 0 && state.tickets != null && (state.error?.offline == true || !LocalPlatform.current.isOnline()) }

@Composable
private fun Tickets(store: SupportStore) {
    val state by store.state.collectAsState()
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TicketFilter.All) }
    LaunchedEffect(store) { store.refresh() }
    WhenBackOnline { store.refresh() }
    // After a failure, a new try shows the skeleton again and not the same error.
    val failed = state.error != null && !state.loading
    TicketsScreen(
        TicketsView(state.tickets, failed, search, filter, state.unread, state.loading, offlineSince(state)),
        { search = it }, { filter = it }, { nav.open(SupportRoute.Ticket(it.id)) }, { nav.open(SupportRoute.New()) },
    ) { scope.launch { store.refresh() } }
}

@Composable
private fun NewTicket(store: SupportStore, serviceId: String?) {
    val data = accountState().data
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val pick = rememberPicker()
    val services = data?.summary?.services.orEmpty().filterNot(ServiceState::ended).map { About(it.id, it.title) }
    var view by remember { mutableStateOf(NewTicketView(about = serviceId?.let { data?.service(it)?.id })) }
    val submit = rememberAction(
        onError = { error ->
            when (error.code) {
                "invalid_subject" -> view = view.copy(subjectError = t("Subject must be at least 3 characters."))
                "invalid_message" -> view = view.copy(messageError = t("Message must be at least 10 characters."))
                else -> toasts.show(Mood.Error, supportError(error))
            }
        },
    ) {
        // Its last line names the service to the team, whatever the version of the server.
        val about = services.firstOrNull { it.id == view.about }
        val message = view.message.trim() + about?.let { "\n\nService: ${it.name}" }.orEmpty()
        val created = store.create(view.department, view.subject, message, uploads(view.files), about?.id?.takeIf { it.startsWith("service:") }?.substringAfter(':'), view.priority)
        nav.replace(Submitted(created.id, created.reference))
    }
    NewTicketScreen(
        view.copy(services = services, sending = submit.busy),
        onSheet = { view = view.copy(sheet = it) },
        onDepartment = { view = view.copy(department = it, sheet = null) },
        onAbout = { view = view.copy(about = it, sheet = null) },
        onPriority = { view = view.copy(priority = it, sheet = null) },
        onSubject = { view = view.copy(subject = it.take(SupportLimits.subject.last), subjectError = null) },
        // Room is kept for the line of the service.
        onMessage = { view = view.copy(message = it.take(SupportLimits.message.last - 300), messageError = null) },
        onAttach = { pick(view.files) { view = view.copy(files = it) } },
        onRemove = { view = view.copy(files = view.files - it) },
        onSubmit = {
            val short = view.subject.trim().length < SupportLimits.subject.first
            val brief = view.message.trim().length < SupportLimits.message.first
            view = view.copy(
                subjectError = if (short) t("Subject must be at least 3 characters.") else null,
                messageError = if (brief) t("Message must be at least 10 characters.") else null,
            )
            if (!short && !brief) submit()
        },
    )
}

@Composable
private fun Conversation(store: SupportStore, id: String) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val pick = rememberPicker()
    val state by store.state.collectAsState()
    val thread = state.threads[id]
    val ticket = thread?.ticket ?: state.tickets?.firstOrNull { it.id == id }
    DisposableEffect(store, id) {
        store.opened = id
        onDispose { if (store.opened == id) store.opened = null }
    }
    LaunchedEffect(store, id) { store.open(id) }
    WhenBackOnline { store.open(id) }
    LaunchedEffect(id, thread?.messages?.size) { if (thread != null) quietly { kmer.notifications.ticketRead(id) } }

    var text by remember(id) { mutableStateOf("") }
    var files by remember(id) { mutableStateOf(emptyList<PickedFile>()) }
    var window by remember { mutableStateOf<TicketWindow?>(null) }
    val refused: (ApiError) -> Unit = { toasts.show(Mood.Error, supportError(it)) }
    val send = rememberAction(
        onError = {
            // The text is under the messages now, with its own "Try again".
            text = ""
            files = emptyList()
            if (it.code != ApiError.NO_ANSWER) refused(it)
        },
    ) {
        store.reply(id, text, uploads(files))
        text = ""
        files = emptyList()
    }
    val retry = rememberAction({ if (it.code != ApiError.NO_ANSWER) refused(it) }) { store.retry(id) }
    val close = rememberAction(refused) {
        store.close(id)
        window = null
    }

    var downloading by remember { mutableStateOf<Attachment?>(null) }
    fun download(file: Attachment) {
        if (downloading != null) return
        downloading = file
        scope.launch {
            try {
                platform.openFile(file.name, file.contentType, store.download(file))
            } catch (_: ApiError) {
                toasts.show(Mood.Error, t("Unable to open this document."), t("Try again")) { download(file) }
            } finally {
                downloading = null
            }
        }
    }

    var editing by remember(id) { mutableStateOf<Boolean?>(null) }
    var comment by remember(id) { mutableStateOf<String?>(null) }
    var chosen by remember(id) { mutableStateOf<Boolean?>(null) }
    val helpful = chosen ?: ticket?.rating?.let { it == "up" }
    val written = comment ?: ticket?.ratingComment.orEmpty()
    val rate = rememberAction({ chosen = null; refused(it) }) {
        chosen?.let { store.rate(id, it, written) }
        chosen = null
    }
    val sendComment = rememberAction(refused) {
        store.rate(id, helpful ?: return@rememberAction, written)
        editing = false
    }

    if (thread == null && state.threadErrors[id] != null) return ErrorPage(Tab.Support) { scope.launch { store.open(id) } }
    TicketScreen(
        TicketView(
            ticket, thread?.messages, state.unsent[id]?.text, retry.busy, text, files, send.busy, downloading?.id,
            if (thread != null && thread.ticket.closed) RatingView(helpful, written, editing == false || (editing == null && helpful != null), rate.busy, sendComment.busy) else null,
            window, close.busy, if (thread != null) offlineSince(state) else null,
        ),
        TicketActions(
            onWindow = { window = it },
            onCopy = {
                platform.copy(ticket?.reference.orEmpty())
                window = null
            },
            onClose = { close() },
            onReply = { text = it },
            onAttach = { pick(files) { files = it } },
            onRemove = { files = files - it },
            onSend = { send() },
            onRetry = { retry() },
            onFile = ::download,
            onRate = {
                editing = true
                chosen = it
                rate()
            },
            onComment = { comment = it },
            onSendComment = { sendComment() },
            onChangeRating = { editing = true },
        ),
    )
}

/** Files over the limit are said so on the screen and never leave. */
private fun uploads(files: List<PickedFile>) = files.filterNot { it.tooLarge }.map { Upload(it.name, it.type, it.bytes) }

/** Adds files to the ones already chosen, three at most. */
@Composable
private fun rememberPicker(): (List<PickedFile>, (List<PickedFile>) -> Unit) -> Unit {
    val platform = LocalPlatform.current
    return remember(platform) { { chosen, onFiles -> platform.pickFiles(SupportLimits.types) { onFiles((chosen + it).take(SupportLimits.FILES)) } } }
}

private inline fun quietly(block: () -> Unit) = try {
    block()
} catch (_: ApiError) {
    // Only the dot of a notification: the next reading corrects it.
}

private fun supportError(error: ApiError): String = when (error.code) {
    "attachment_too_large" -> t("This file is larger than 10 MB.")
    "ticket_not_found", "ticket_create_failed", "support_reply_failed", "attachment_upload_failed", "attachment_save_failed", "invalid_attachment", "rating_not_available" -> t("Something went wrong")
    else -> errorText(error)
}
