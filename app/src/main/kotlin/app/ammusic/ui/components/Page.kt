package app.ammusic.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ammusic.ui.shell.TopBarHeight
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.tr
import kotlinx.coroutines.launch

val LocalCanGoBack = compositionLocalOf { false }

@Composable
fun Page(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    title: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    top: Dp = TopBarHeight + 6.dp,
    content: LazyListScope.() -> Unit,
) {
    val canGoBack = LocalCanGoBack.current
    Box(modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = 56.dp)) {
            if (title != null || canGoBack) {
                item(key = "pageTitle", contentType = "title") { PageTitle(title, trailing) }
            }
            content()
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(state),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = TopBarHeight + 4.dp, bottom = 4.dp, end = 3.dp),
        )
    }
}

@Composable
fun GridPage(
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    title: String? = null,
    minSize: Dp = 168.dp,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: LazyGridScope.() -> Unit,
) {
    val canGoBack = LocalCanGoBack.current
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, top = TopBarHeight + 6.dp, bottom = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            if (title != null || canGoBack) {
                item(key = "pageTitle", span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
                    PageTitle(title, trailing, horizontalPadding = 0.dp)
                }
            }
            content()
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(state),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = TopBarHeight + 4.dp, bottom = 4.dp, end = 3.dp),
        )
    }
}

fun LazyGridScope.fullWidth(key: Any, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
fun PageTitle(title: String?, trailing: (@Composable RowScope.() -> Unit)? = null, horizontalPadding: Dp = PagePadding) {
    Column(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding)) {
        if (LocalCanGoBack.current) BackButton(Modifier.padding(top = 4.dp, bottom = 2.dp))
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AmText(title, style = AmTheme.type.largeTitle, maxLines = 1, modifier = Modifier.weight(1f))
                trailing?.invoke(this)
            }
        }
    }
}

@Composable
fun BackButton(modifier: Modifier = Modifier) {
    val actions = LocalActions.current
    IconButton(AmIcons.ChevronLeft, tr("Retour (Alt+←)", "Back (Alt+Left)"), actions.back, modifier = modifier, tint = AmTheme.colors.textSecondary, size = 30.dp, iconSize = 18.dp)
}

@Composable
fun ScrollRow(
    state: LazyListState,
    arrowTop: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    BoxWithConstraints(modifier.fillMaxWidth().hoverable(source)) {
        val page = constraints.maxWidth * 0.75f
        content()
        val reveal by animateFloatAsState(if (hovered) 1f else 0f, spring(stiffness = 600f), label = "arrows")
        if (reveal > 0.01f) {
            if (state.canScrollBackward) {
                Arrow(AmIcons.ChevronLeft, Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = arrowTop).graphicsLayer { alpha = reveal }) {
                    scope.launch { state.animateScrollBy(-page) }
                }
            }
            if (state.canScrollForward) {
                Arrow(AmIcons.ChevronRight, Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = arrowTop).graphicsLayer { alpha = reveal }) {
                    scope.launch { state.animateScrollBy(page) }
                }
            }
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val colors = AmTheme.colors
    Box(
        modifier
            .size(36.dp)
            .shadow(10.dp, CircleShape)
            .pressable(scale = 0.9f, onClick = onClick)
            .clip(CircleShape)
            .background(colors.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        AmIcon(icon, tint = colors.text, size = 18.dp)
    }
}

fun LazyListScope.padded(key: Any, content: @Composable () -> Unit) {
    item(key = key) { Box(Modifier.padding(horizontal = PagePadding)) { content() } }
}
