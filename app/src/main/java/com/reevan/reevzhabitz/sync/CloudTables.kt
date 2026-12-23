package com.reevan.reevzhabitz.sync

import org.json.JSONObject
import java.time.LocalDate

/**
 * The app's three tables in the cloud (`cloud/schema.sql`): their Data API paths, and how a row
 * is written and read there. Synced in this order — categories before the habits in them, habits
 * before their ticks — so what each refers to is always there first.
 *
 * @param deletionIsFinal a deleted row never comes back (its id is never used again). Pushes then
 *   leave `deleted` out, so an edit made on another device can't undo a deletion; deleting is
 *   [CloudApi.erase]. Otherwise (ticks) `deleted` is sent like any other column.
 */
sealed class CloudTable<T : CloudRow>(
    val path: String,
    val columns: String,
    val order: String,
    val deletionIsFinal: Boolean,
) {
    /** The row's id: unique within the table, the same on every device. */
    abstract fun key(row: T): String

    abstract fun toJson(row: T): JSONObject

    abstract fun fromJson(json: JSONObject): T

    data object Categories : CloudTable<CloudCategory>(
        path = "habit_categories",
        columns = "id,name,color_key,icon_key,deleted,updated_at",
        order = "updated_at.asc,id.asc",
        deletionIsFinal = true,
    ) {
        override fun key(row: CloudCategory) = row.id

        override fun toJson(row: CloudCategory): JSONObject = JSONObject()
            .put("id", row.id)
            .put("name", row.name)
            .put("color_key", row.colorKey)
            .put("icon_key", row.iconKey)

        override fun fromJson(json: JSONObject) = CloudCategory(
            id = json.getString("id"),
            name = json.getString("name"),
            colorKey = json.getString("color_key"),
            iconKey = json.getString("icon_key"),
            deleted = json.getBoolean("deleted"),
        )
    }

    data object Habits : CloudTable<CloudHabit>(
        path = "habits",
        columns = "id,name,description,minimal_description,color_key,icon_key,start_date,created_at," +
            "deleted_on,days,month_days,past_schedules,home_position,category_id,deleted,updated_at",
        order = "updated_at.asc,id.asc",
        deletionIsFinal = true,
    ) {
        override fun key(row: CloudHabit) = row.id

        override fun toJson(row: CloudHabit): JSONObject = JSONObject()
            .put("id", row.id)
            .put("name", row.name)
            .put("description", row.description)
            .put("minimal_description", row.minimalDescription)
            .put("color_key", row.colorKey)
            .put("icon_key", row.iconKey)
            .put("start_date", row.startDate.toString())
            .put("created_at", row.createdAt)
            // JSONObject.NULL, not null: put(key, null) would drop the key, and a habit put back
            // into Home on another device would then stay removed in the cloud.
            .put("deleted_on", row.deletedOn?.toString() ?: JSONObject.NULL)
            .put("days", row.days)
            .put("month_days", row.monthDays)
            .put("past_schedules", row.pastSchedules)
            .put("home_position", row.homePosition)
            .put("category_id", row.categoryId ?: JSONObject.NULL)

        override fun fromJson(json: JSONObject) = CloudHabit(
            id = json.getString("id"),
            name = json.getString("name"),
            description = json.getString("description"),
            minimalDescription = json.getString("minimal_description"),
            colorKey = json.getString("color_key"),
            iconKey = json.getString("icon_key"),
            startDate = LocalDate.parse(json.getString("start_date")),
            createdAt = json.getLong("created_at"),
            deletedOn = json.optDate("deleted_on"),
            days = json.getInt("days"),
            monthDays = json.getInt("month_days"),
            pastSchedules = json.getString("past_schedules"),
            homePosition = json.getInt("home_position"),
            categoryId = if (json.isNull("category_id")) null else json.getString("category_id"),
            deleted = json.getBoolean("deleted"),
        )
    }

    data object Completions : CloudTable<CloudCompletion>(
        path = "habit_completions",
        columns = "habit_id,day,minimal,deleted,updated_at",
        order = "updated_at.asc,habit_id.asc,day.asc",
        deletionIsFinal = false,
    ) {
        override fun key(row: CloudCompletion) = "${row.habitId}/${row.day}"

        override fun toJson(row: CloudCompletion): JSONObject = JSONObject()
            .put("habit_id", row.habitId)
            .put("day", row.day.toString())
            .put("minimal", row.minimal)
            .put("deleted", row.deleted)

        override fun fromJson(json: JSONObject) = CloudCompletion(
            habitId = json.getString("habit_id"),
            day = LocalDate.parse(json.getString("day")),
            minimal = json.getBoolean("minimal"),
            deleted = json.getBoolean("deleted"),
        )
    }

    companion object {
        /** Every table, in the order they sync. */
        val all: List<CloudTable<*>> get() = listOf(Categories, Habits, Completions)
    }
}

private fun JSONObject.optDate(name: String): LocalDate? =
    if (isNull(name)) null else LocalDate.parse(getString(name))
