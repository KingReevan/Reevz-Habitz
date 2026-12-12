package com.reevan.reevzhabitz.ui.categories

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzhabitz.ui.common.HabitCard
import com.reevan.reevzhabitz.ui.common.HabitCardDivider
import com.reevan.reevzhabitz.ui.common.SameHeightCards
import com.reevan.reevzhabitz.ui.common.sameHeightCard
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons

/** "New category": the Categories list's one action. */
const val NEW_CATEGORY = "New category"

/**
 * Menu > Categories: every category as a card — coloured edge and icon like a habit's, with how
 * many habits are in it — A to Z. Tapping one opens its page ([onOpen]); "New category" at the
 * bottom right opens a blank one ([onNew]).
 */
@Composable
fun CategoriesScreen(
    onOpen: (categoryId: Long) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = viewModel(factory = CategoriesViewModel.Factory),
) {
    val list by viewModel.list.collectAsStateWithLifecycle()
    val all = list ?: return

    Column(modifier.fillMaxSize()) {
        if (all.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
            ) {
                Text(
                    text = "No categories yet.\nGroup habits, like Cardio or Reading, to see " +
                        "how each part of life is going.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            SameHeightCards(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                all.forEach { item ->
                    key(item.category.id) {
                        HabitCard(
                            name = item.category.name,
                            color = HabitColors.forKey(item.category.colorKey),
                            icon = HabitIcons.forKey(item.category.iconKey),
                            description = habitCount(item.habitCount),
                            onClick = { onOpen(item.category.id) },
                            modifier = Modifier.sameHeightCard(),
                        )
                        HabitCardDivider()
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Box(Modifier.weight(1f))
            Button(onClick = onNew, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(NEW_CATEGORY)
            }
        }
    }
}

/** "No habits", "1 habit", "3 habits". */
fun habitCount(count: Int): String = when (count) {
    0 -> "No habits"
    1 -> "1 habit"
    else -> "$count habits"
}
