package com.reevan.reevzhabitz.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons
import com.reevan.reevzhabitz.ui.theme.current

/**
 * A category's icon in white on its colour: a small copy of a card's edge, for where a category
 * is named beside other things (Home's hold menu, the Category field). Decorative: the name next
 * to it says which category it is.
 */
@Composable
fun CategoryBadge(category: Category, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(24.dp)
            .background(HabitColors.forKey(category.colorKey).current, RoundedCornerShape(6.dp)),
    ) {
        Icon(
            painter = painterResource(HabitIcons.forKey(category.iconKey).drawable),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}
