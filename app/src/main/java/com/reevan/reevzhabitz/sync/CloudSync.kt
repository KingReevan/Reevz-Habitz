package com.reevan.reevzhabitz.sync

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.ErasedRow
import com.reevan.reevzhabitz.data.HabitToSync
import com.reevan.reevzhabitz.data.SyncDao
import com.reevan.reevzhabitz.data.MonthDays
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Weekdays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant

/** Signed in to the cloud or not, and how the last sync went. */
sealed interface CloudState {
    /** Everything stays on this phone. [note] says why, when the session ended by itself. */
    data class SignedOut(val note: String? = null) : CloudState

    data class SignedIn(val email: String, val status: SyncStatus) : CloudState
}

sealed interface SyncStatus {
    data object Syncing : SyncStatus

    data class Synced(val at: Instant) : SyncStatus

    /** The cloud couldn't be reached; changes stay here and go up at the next sync. */
    data object Offline : SyncStatus

    data class Failed(val reason: String) : SyncStatus
}

/**
 * Cloud backup and sync, as in Reevz Actz. Signed out, it does nothing and the app is as before.
 * Signed in, each sync sends this phone's changes — rows with `dirty` > 0, then what was deleted
 * here (`erased_rows`, `erased_completions`) — then fetches every change made since the last one,
 * table by table — by another device, or this one — and applies it ([SyncDao]). The cloud stamps
 * each change with its own clock, and the last change to reach it wins, except that a deleted
 * category or habit stays deleted.
 *
 * A sync runs shortly after each change here (whenever something is waiting to go up), when the
 * app comes on screen, and every minute while it's there (MainActivity). Both keep everything.
 *
 * @param syncOnChange sync by itself a moment after each change here. Off in tests that sync by
 *   hand.
 */
class CloudSync(
    private val api: CloudApi,
    private val store: CloudStore,
    private val dao: SyncDao,
    private val scope: CoroutineScope,
    private val now: () -> Instant = Instant::now,
    private val waitMillis: Long = 1_500,
    syncOnChange: Boolean = true,
) {
    private val _state = MutableStateFlow<CloudState>(
        store.session?.let { CloudState.SignedIn(it.email, SyncStatus.Syncing) } ?: CloudState.SignedOut(),
    )
    val state: StateFlow<CloudState> = _state.asStateFlow()

    val signedIn: Boolean get() = store.session != null

    /** The email last signed in with. */
    val lastEmail: String get() = store.lastEmail

    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val syncing = Mutex()
    private var token: CloudToken? = null

    init {
        scope.launch {
            for (request in requests) {
                // Gathers a burst of changes (ticking several habits) into one sync.
                delay(waitMillis)
                requests.tryReceive()
                sync()
            }
        }
        if (syncOnChange) {
            // Every write a screen makes leaves something waiting to go up; pulled changes don't.
            scope.launch {
                dao.observeUnsynced().collect { waiting -> if (waiting > 0) syncSoon() }
            }
        }
    }

    /** Syncs in a moment. Does nothing while signed out. */
    fun syncSoon() {
        if (signedIn) requests.trySend(Unit)
    }

    /** Syncs now, if signed in: sends this phone's changes, then fetches the cloud's. */
    suspend fun sync() = syncing.withLock {
        val session = store.session ?: return@withLock
        show(SyncStatus.Syncing)
        val status = try {
            val jwt = jwt(session) ?: return@withLock endSession()
            try {
                pushThenPull(jwt)
            } catch (e: SessionExpired) {
                token = null
                pushThenPull(jwt(session) ?: return@withLock endSession())
            }
            SyncStatus.Synced(now())
        } catch (e: IOException) {
            SyncStatus.Offline
        } catch (e: CloudError) {
            SyncStatus.Failed(e.message.orEmpty())
        } catch (e: SessionExpired) {
            SyncStatus.Failed("The cloud turned the sign-in down. Try signing in again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncStatus.Failed("Unexpected reply from the cloud.")
        }
        show(status)
    }

    /**
     * Signs in ([newAccount]: creates the account first). Everything on this phone then goes up to
     * the account, and everything the account has comes down, in a sync that starts at once (and
     * goes on if the screen closes). Throws [CloudError] (to show) or IOException.
     */
    suspend fun signIn(email: String, password: String, newAccount: Boolean) {
        val session = if (newAccount) api.signUp(email.trim(), password) else api.signIn(email.trim(), password)
        syncing.withLock {
            store.signedIn(session)
            token = null
            dao.markAllUnsynced()
            _state.value = CloudState.SignedIn(session.email, SyncStatus.Syncing)
        }
        scope.launch { sync() }
    }

    /** Signs out. What's on the phone stays; it just stops syncing. */
    fun signOut() {
        val session = store.session ?: return
        store.signedOut()
        token = null
        _state.value = CloudState.SignedOut()
        scope.launch { runCatching { api.signOut(session.cookie) } }
    }

    private suspend fun pushThenPull(jwt: String) {
        // Up: categories before the habits in them, habits before their ticks; deletions last.
        for (batch in dao.unsyncedCategories().chunked(PAGE)) {
            api.push(jwt, CloudTable.Categories, batch.map(::toCloud))
            batch.forEach { dao.markCategorySynced(it.id, it.dirty) }
        }
        for (batch in dao.unsyncedHabits().chunked(PAGE)) {
            api.push(jwt, CloudTable.Habits, batch.map(::toCloud))
            batch.forEach { dao.markHabitSynced(it.habit.id, it.habit.dirty) }
        }
        for (batch in dao.unsyncedCompletions().chunked(PAGE)) {
            val rows = batch.map { CloudCompletion(it.habitUuid, it.completion.date, it.completion.minimal) }
            api.push(jwt, CloudTable.Completions, rows)
            batch.forEach { dao.markCompletionSynced(it.completion.habitId, it.completion.date, it.completion.dirty) }
        }
        for (batch in dao.unsyncedUnticks().chunked(PAGE)) {
            val rows = batch.map { CloudCompletion(it.habitUuid, it.date, minimal = false, deleted = true) }
            api.push(jwt, CloudTable.Completions, rows)
            batch.forEach { dao.forgetUntick(it.habitId, it.date) }
        }
        for (batch in dao.erased(ErasedRow.KIND_HABIT).chunked(ERASE_PAGE)) {
            api.erase(jwt, CloudTable.Habits, batch)
            dao.forgetErased(batch)
        }
        for (batch in dao.erased(ErasedRow.KIND_CATEGORY).chunked(ERASE_PAGE)) {
            api.erase(jwt, CloudTable.Categories, batch)
            dao.forgetErased(batch)
        }

        // Down, in the same order, so what each row refers to is here before it.
        pullAll(jwt, CloudTable.Categories) { rows -> dao.applyCategories(rows) }
        pullAll(jwt, CloudTable.Habits) { rows ->
            fetchCategoriesOf(jwt, rows)
            dao.applyHabits(rows)
        }
        pullAll(jwt, CloudTable.Completions) { rows ->
            // A habit made on another device after this sync pulled habits, and ticked since.
            val missing = rows.map { it.habitId }.distinct().filterNot { dao.knowsHabit(it) }
            if (missing.isNotEmpty()) {
                val habits = missing.chunked(ERASE_PAGE).flatMap { api.find(jwt, CloudTable.Habits, it) }
                fetchCategoriesOf(jwt, habits)
                dao.applyHabits(habits)
            }
            dao.applyCompletions(rows)
        }
    }

    /** Every change to [table] since its cursor, page by page, each applied with [apply]. */
    private suspend fun <T : CloudRow> pullAll(jwt: String, table: CloudTable<T>, apply: suspend (List<T>) -> Unit) {
        var since = store.cursor(table)?.let(::pullFrom)
        do {
            val page = api.pull(jwt, table, since, PAGE)
            apply(page.map { it.row })
            page.lastOrNull()?.let { last ->
                since = last.updatedAt
                store.setCursor(table, laterOf(store.cursor(table), last.updatedAt))
            }
        } while (page.size == PAGE)
    }

    /** Brings down categories [habits] are in that this phone hasn't seen: made since they were pulled. */
    private suspend fun fetchCategoriesOf(jwt: String, habits: List<CloudHabit>) {
        val missing = habits.mapNotNull { it.categoryId }.distinct().filterNot { dao.knowsCategory(it) }
        if (missing.isEmpty()) return
        dao.applyCategories(missing.chunked(ERASE_PAGE).flatMap { api.find(jwt, CloudTable.Categories, it) })
    }

    /** A JWT good for at least another minute, or null if the session has ended. */
    private suspend fun jwt(session: CloudSession): String? {
        token?.takeIf { it.expiresAt.isAfter(now().plusSeconds(60)) }?.let { return it.jwt }
        val fresh = api.token(session.cookie) ?: return null
        fresh.cookie?.let(store::renewCookie)
        token = fresh
        return fresh.jwt
    }

    private fun endSession() {
        store.signedOut()
        token = null
        _state.value = CloudState.SignedOut(note = "You were signed out. Sign in again to keep syncing.")
    }

    private fun show(status: SyncStatus) {
        val session = store.session ?: return
        _state.value = CloudState.SignedIn(session.email, status)
    }

    private companion object {
        /** Rows per request, each way. */
        const val PAGE = 500

        /** Ids per request when they go in the address (deleting, finding). */
        const val ERASE_PAGE = 100
    }
}

private fun toCloud(category: Category) = CloudCategory(
    id = category.uuid,
    name = category.name,
    colorKey = category.colorKey,
    iconKey = category.iconKey,
)

private fun toCloud(row: HabitToSync) = with(row.habit) {
    CloudHabit(
        id = uuid,
        name = name,
        description = description,
        minimalDescription = minimalDescription,
        colorKey = colorKey,
        iconKey = iconKey,
        startDate = startDate,
        createdAt = createdAt,
        deletedOn = deletedOn,
        days = Weekdays.toMask(days),
        monthDays = MonthDays.toMask(monthDays),
        pastSchedules = PastSchedule.encode(pastSchedules),
        homePosition = homePosition,
        // A category id that matches none reads as no category (see Category).
        categoryId = row.categoryUuid,
    )
}
