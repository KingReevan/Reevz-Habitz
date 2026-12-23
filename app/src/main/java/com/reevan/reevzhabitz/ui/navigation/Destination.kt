package com.reevan.reevzhabitz.ui.navigation

import com.reevan.reevzhabitz.timer.formatTimer

/**
 * Every screen in the app. [label] is the screen's breadcrumb, and for the eight Menu screens also
 * its Menu button text.
 *
 * [route] is a string form used only to save the back stack across process death; [fromRoute]
 * reverses it.
 */
sealed class Destination(val label: String, val route: String) {
    data object Home : Destination("Home", "home")
    data object Menu : Destination("Menu", "menu")
    data object AddHabit : Destination("Add Habit", "add")

    // Add Habit's Advanced options page (the days a habit is due on).
    data object AddHabitOptions : Destination("Advanced", "add/advanced")
    data object RemoveHabit : Destination("Remove Habit", "remove")
    data object EditHabitList : Destination("Edit Habit", "edit")
    data object StatisticsList : Destination("Statistics", "stats")

    // Statistics with its toggle on Categories: the same screen, swapped in place of
    // StatisticsList (never pushed), so Back from a category's page returns to it while every
    // visit from the Menu starts on Habits.
    data object StatisticsCategories : Destination("Statistics", "stats/categories")
    data object Settings : Destination("Settings", "settings")
    data object Timer : Destination("Timer", "timer")
    data object HabitOrder : Destination("Habit Order", "order")
    data object Categories : Destination("Categories", "categories")
    data object NewCategory : Destination("New", "categories/new")
    data object NewTimer : Destination("New", "timer/new")

    // A saved timer's page; its crumb is its length, e.g. "25:00".
    data class SavedTimer(val duration: Long) :
        Destination(formatTimer(duration), "timer/$duration")

    // The per-habit screens have short generic crumbs, by the owner's choice; the screens
    // themselves show which habit they are about.
    data class EditHabit(val habitId: Long) : Destination("Edit", "edit/$habitId")

    // The editor's Advanced options page (the days it is due on): the same editor, so its unsaved
    // edits live on while this shows (see ReevzHabitzApp).
    data class EditHabitOptions(val habitId: Long) : Destination("Advanced", "edit/$habitId/advanced")
    data class HabitStatistics(val habitId: Long) : Destination("Stats", "stats/$habitId")
    data class EditCategory(val categoryId: Long) : Destination("Edit", "categories/$categoryId")
    data class CategoryStatistics(val categoryId: Long) :
        Destination("Stats", "category-stats/$categoryId")

    // Both lists are lazy on purpose. The companion is initialised as part of Destination itself,
    // before its nested objects exist, so an eager listOf(Home, ...) here captures nulls.
    companion object {
        private val EDIT_OPTIONS = Regex("edit/(\\d+)/advanced")

        /** The Menu screen's buttons, top to bottom. */
        val menuEntries: List<Destination> by lazy {
            listOf(
                AddHabit, RemoveHabit, EditHabitList, HabitOrder, Categories, StatisticsList,
                Settings, Timer,
            )
        }

        private val fixed: List<Destination> by lazy {
            listOf(
                Home, Menu, AddHabit, AddHabitOptions, RemoveHabit, EditHabitList, StatisticsList,
                Settings, Timer, NewTimer, HabitOrder, Categories, NewCategory,
                StatisticsCategories,
            )
        }

        fun fromRoute(route: String): Destination {
            fixed.firstOrNull { it.route == route }?.let { return it }
            EDIT_OPTIONS.matchEntire(route)?.let { return EditHabitOptions(it.groupValues[1].toLong()) }
            val (prefix, arg) = route.split('/', limit = 2).let { it[0] to it.getOrNull(1) }
            val number = requireNotNull(arg?.toLongOrNull()) { "Unknown route: $route" }
            return when (prefix) {
                "edit" -> EditHabit(number)
                "stats" -> HabitStatistics(number)
                "categories" -> EditCategory(number)
                "category-stats" -> CategoryStatistics(number)
                "timer" -> {
                    require(number > 0) { "Unknown route: $route" }
                    SavedTimer(number)
                }
                else -> throw IllegalArgumentException("Unknown route: $route")
            }
        }
    }
}
