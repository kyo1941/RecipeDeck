package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.item.Item
import kotlinx.collections.immutable.ImmutableList

internal const val MAX_SHOWN_FOUND_ITEMS = 5
private val FOUND_ITEMS_HEIGHT = 48.dp
private val FOUND_ITEMS_BAND_HEIGHT = FOUND_ITEMS_HEIGHT + DividerDefaults.Thickness

/**
 * 候補の帯を一覧の下に重ねる。帯が出入りしても一覧の高さと位置は変わらない。
 * 材料名の欄が帯の下に隠れないように、欄にフォーカスがある間は、帯が出る前から帯の高さを空けた位置まで一覧を送る。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListWithFoundItemsBand(
    foundItems: ImmutableList<Item>,
    isIngredientNameFocused: () -> Boolean,
    onItemSelect: (Item) -> Unit,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val platformSpec = LocalBringIntoViewSpec.current
    val bandHeight = with(LocalDensity.current) { FOUND_ITEMS_BAND_HEIGHT.toPx() }
    val isNameFocused by rememberUpdatedState(isIngredientNameFocused)
    val aboveBandSpec = remember(platformSpec, bandHeight) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                platformSpec.calculateScrollDistance(offset, size, if (isNameFocused()) containerSize - bandHeight else containerSize)
        }
    }

    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides aboveBandSpec) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = FOUND_ITEMS_BAND_HEIGHT),
                verticalArrangement = verticalArrangement,
                content = content,
            )
        }
        if (foundItems.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(FOUND_ITEMS_BAND_HEIGHT),
            ) {
                Column {
                    HorizontalDivider()
                    FoundItems(foundItems, onItemSelect, Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}

@Composable
internal fun FoundItems(foundItems: ImmutableList<Item>, onItemSelect: (Item) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(FOUND_ITEMS_HEIGHT).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        foundItems.forEach { item ->
            SuggestionChip(onClick = { onItemSelect(item) }, label = { Text(item.displayName.value) })
        }
    }
}
