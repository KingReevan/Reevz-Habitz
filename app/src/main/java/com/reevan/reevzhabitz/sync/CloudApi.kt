package com.reevan.reevzhabitz.sync

import java.time.Instant
import java.time.LocalDate

/**
 * The cloud as the app sees it: Neon Auth for signing in, the Neon Data API for the habits, their
 * ticks and the categories ([NeonCloud]). An interface so CloudSyncTest can stand in for it.
 *
 * Failures: [CloudError] carries a message to show; [SessionExpired] means the JWT ran out
 * mid-sync; anything else (an IOException) means the cloud couldn't be reached.
 */
interface CloudApi {

    suspend fun signIn(email: String, password: String): CloudSession

    suspend fun signUp(email: String, password: String): CloudSession

    /** Ends [cookie]'s session in the cloud. */
    suspend fun signOut(cookie: String)

    /** A fresh JWT for [cookie]'s session (which this also keeps alive), or null if it has ended. */
    suspend fun token(cookie: String): CloudToken?

    /**
     * Saves [rows] in [table] as they are here: added or changed. For a table whose deletions are
     * final ([CloudTable.deletionIsFinal]) this never touches `deleted`, so it can't undo one.
     */
    suspend fun <T : CloudRow> push(jwt: String, table: CloudTable<T>, rows: List<T>)

    /** Marks the rows of [table] with these [ids] deleted, where the cloud has them. */
    suspend fun erase(jwt: String, table: CloudTable<*>, ids: List<String>)

    /**
     * Up to [limit] rows of [table] changed in the cloud after [since] (an `updated_at`; null for
     * all), oldest change first.
     */
    suspend fun <T : CloudRow> pull(jwt: String, table: CloudTable<T>, since: String?, limit: Int): List<Pulled<T>>

    /** The rows of [table] (one with ids) with these [ids], as the cloud has them. */
    suspend fun <T : CloudRow> find(jwt: String, table: CloudTable<T>, ids: List<String>): List<T>
}

/** A signed-in session: [cookie] is Neon Auth's session token, kept on the phone. */
data class CloudSession(val cookie: String, val userId: String, val email: String)

/** A Data API token and when it runs out. [cookie] is set when Neon Auth renewed the session's. */
data class CloudToken(val jwt: String, val expiresAt: Instant, val cookie: String? = null)

/** A row as the cloud has it, and when it last changed there (the cloud's clock). */
data class Pulled<T>(val row: T, val updatedAt: String)

/** A row of one of the cloud's tables. [deleted]: gone for good (a category, a habit) or unticked. */
sealed interface CloudRow {
    val deleted: Boolean
}

/** A category in the cloud; [id] is its uuid. */
data class CloudCategory(
    val id: String,
    val name: String,
    val colorKey: String,
    val iconKey: String,
    override val deleted: Boolean = false,
) : CloudRow

/**
 * A habit in the cloud; [id] is its uuid, [categoryId] its category's (or null), [days] its
 * weekdays and [monthDays] its days of the month as the app's masks (see Weekdays, MonthDays),
 * [pastSchedules] its earlier schedules as the app writes them (PastSchedule.encode), [deletedOn]
 * the day it was removed with its stats kept.
 */
data class CloudHabit(
    val id: String,
    val name: String,
    val description: String,
    val minimalDescription: String,
    val colorKey: String,
    val iconKey: String,
    val startDate: LocalDate,
    val createdAt: Long,
    val deletedOn: LocalDate?,
    val days: Int,
    val homePosition: Int,
    val categoryId: String?,
    override val deleted: Boolean = false,
    val monthDays: Int = 0,
    val pastSchedules: String = "",
) : CloudRow

/** A habit (by uuid) ticked on a [day]; [deleted] = unticked. */
data class CloudCompletion(
    val habitId: String,
    val day: LocalDate,
    val minimal: Boolean,
    override val deleted: Boolean = false,
) : CloudRow

/** Something the cloud refused, with [message] fit to show. */
class CloudError(message: String) : Exception(message)

/** The Data API turned the JWT down (it expired); a fresh one is needed. */
class SessionExpired : Exception()
