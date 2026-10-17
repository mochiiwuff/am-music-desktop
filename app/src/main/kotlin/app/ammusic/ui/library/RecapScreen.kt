package app.ammusic.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ammusic.data.library.LibraryRepository
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.EmptyState
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.RowCoverSize
import app.ammusic.ui.components.ScrollRow
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.SegmentedControl
import app.ammusic.ui.components.TileCoverSize
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.player.ArtworkWash
import app.ammusic.ui.player.rememberPlayerColors
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

enum class RecapPeriod { Month, Year, All }

class RankedTrack(val track: YtTrack, val plays: Int, val minutes: Int)

class RankedArtist(val name: String, val artistId: String?, val cover: String?, val plays: Int, val minutes: Int)

class Recap(val minutes: Int, val tracks: List<RankedTrack>, val artists: List<RankedArtist>)

class RecapViewModel(library: LibraryRepository) : ViewModel() {
    val period = MutableStateFlow(RecapPeriod.Month)

    @OptIn(ExperimentalCoroutinesApi::class)
    val recap: StateFlow<Recap?> = period.flatMapLatest { chosen ->
        library.trackPlays(since(chosen)).map { rows ->
            val tracks = rows.map { (track, stats) -> RankedTrack(track, stats.plays, (stats.listened / 60_000L).toInt()) }
            val artists = rows.groupBy { (track, _) -> track.artists.substringBefore(", ").ifBlank { tr("Artiste inconnu", "Unknown artist") } }
                .map { (name, entries) ->
                    val best = entries.maxBy { it.second.plays }.first
                    RankedArtist(
                        name = name,
                        artistId = entries.firstNotNullOfOrNull { it.first.artistId },
                        cover = best.thumbnail,
                        plays = entries.sumOf { it.second.plays },
                        minutes = (entries.sumOf { it.second.listened } / 60_000L).toInt(),
                    )
                }
                .sortedWith(compareByDescending<RankedArtist> { it.plays }.thenByDescending { it.minutes })
            Recap((rows.sumOf { it.second.listened } / 60_000L).toInt(), tracks, artists)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun since(period: RecapPeriod): Long {
        if (period == RecapPeriod.All) return 0L
        return Calendar.getInstance().apply {
            if (period == RecapPeriod.Year) set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

@Composable
fun RecapScreen(viewModel: RecapViewModel) {
    val actions = LocalActions.current
    val period by viewModel.period.collectAsStateWithLifecycle()
    val recap by viewModel.recap.collectAsStateWithLifecycle()
    val labels = listOf(tr("Ce mois-ci", "This month"), tr("Cette année", "This year"), tr("Depuis toujours", "All time"))

    Page(title = tr("Récap", "Recap"), trailing = {
        SegmentedControl(labels, period.ordinal, Modifier.width(380.dp)) { viewModel.period.value = RecapPeriod.entries[it] }
    }) {
        val current = recap ?: return@Page
        if (current.tracks.isEmpty()) {
            item(key = "empty") { EmptyState(AmIcons.Chart, tr("Pas encore de récap", "No recap yet"), text = tr("Il se remplit au fil de vos écoutes.", "It fills up as you listen.")) }
            return@Page
        }
        item(key = "hero", contentType = "hero") {
            Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Hero(current, period, Modifier.width(520.dp).height(300.dp))
                current.artists.firstOrNull()?.let { TopArtist(it, Modifier.weight(1f)) }
            }
        }
        item(key = "tracksHeader", contentType = "header") { SectionHeader(tr("Titres les plus écoutés", "Top songs"), Modifier.padding(horizontal = PagePadding), top = 34.dp) }
        item(key = "tracks", contentType = "tracks") {
            val top = current.tracks.take(10)
            Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding - 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                top.withIndex().chunked(5).forEach { column ->
                    Column(Modifier.weight(1f)) {
                        column.forEach { (index, ranked) -> RankedTrackRow(index, ranked) { actions.playAll(top.map { it.track }, index, null) } }
                    }
                }
                if (top.size <= 5) Spacer(Modifier.weight(1f))
            }
        }
        if (current.artists.size > 1) {
            item(key = "artistsHeader", contentType = "header") { SectionHeader(tr("Artistes les plus écoutés", "Top artists"), Modifier.padding(horizontal = PagePadding), top = 34.dp) }
            item(key = "artists", contentType = "artists") { ArtistStrip(current.artists.take(12)) }
        }
    }
}

@Composable
private fun Hero(recap: Recap, period: RecapPeriod, modifier: Modifier) {
    val palette = rememberPlayerColors(recap.tracks.firstOrNull()?.track?.thumbnail, stiffness = 60f)
    val counter = remember { Animatable(0f) }
    LaunchedEffect(recap.minutes, period) {
        counter.snapTo(0f)
        counter.animateTo(recap.minutes.toFloat(), tween(1_100, easing = FastOutSlowInEasing))
    }
    val caption = when (period) {
        RecapPeriod.Month -> tr("ce mois-ci", "this month")
        RecapPeriod.Year -> tr("cette année", "this year")
        RecapPeriod.All -> tr("depuis le début", "since the start")
    }
    Box(modifier.shadow(20.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x40000000), spotColor = Color(0x59000000)).clip(RoundedCornerShape(22.dp))) {
        ArtworkWash(recap.tracks.firstOrNull()?.track?.thumbnail, palette, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.SpaceBetween) {
            AmText(
                text = tr("Minutes d'écoute", "Minutes listened").uppercase(),
                style = AmTheme.type.caption.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold),
                color = Color(0xCCFFFFFF),
            )
            Column {
                AmText(
                    text = "%,d".format(counter.value.toInt()).replace(',', ' '),
                    style = AmTheme.type.hero.copy(fontSize = 72.sp, lineHeight = 74.sp, fontFeatureSettings = "tnum"),
                    color = Color.White,
                )
                AmText(caption, style = AmTheme.type.subhead, color = Color(0xCCFFFFFF))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Stat("${recap.tracks.size}", counted(recap.tracks.size, "titre", "song"))
                Stat("${recap.artists.size}", counted(recap.artists.size, "artiste", "artist"))
                recap.tracks.sumOf { it.plays }.let { Stat("$it", counted(it, "écoute", "play")) }
            }
        }
    }
}

private fun counted(count: Int, fr: String, en: String) = tr(if (count > 1) "${fr}s" else fr, if (count == 1) en else "${en}s")

@Composable
private fun Stat(value: String, label: String) {
    Column {
        AmText(value, style = AmTheme.type.section.copy(fontFeatureSettings = "tnum"), color = Color.White)
        AmText(label, style = AmTheme.type.footnote, color = Color(0xB3FFFFFF))
    }
}

@Composable
private fun TopArtist(artist: RankedArtist, modifier: Modifier) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val open = artist.artistId?.let { id -> Modifier.pressable(scale = 0.98f, label = artist.name) { actions.navigate(ArtistRoute(id, artist.name, null)) } } ?: Modifier
    Column(modifier.then(open)) {
        Cover(artist.cover, Modifier.size(150.dp), circle = true, requestSize = TileCoverSize, elevated = true)
        AmText(tr("Artiste n°1", "Top artist").uppercase(), style = AmTheme.type.caption.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold), color = colors.accent, modifier = Modifier.padding(top = 18.dp))
        AmText(artist.name, style = AmTheme.type.title, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        AmText("${artist.plays} ${counted(artist.plays, "écoute", "play")} · ${artist.minutes} min", style = AmTheme.type.subhead, color = colors.textSecondary)
    }
}

@Composable
private fun RankedTrackRow(index: Int, ranked: RankedTrack, onClick: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered) colors.hover else Color.Transparent)
            .hoverable(source)
            .pressable(scale = 0.99f, source = source, onDoubleClick = onClick, onClick = {})
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmText(
            text = "${index + 1}",
            style = AmTheme.type.headline.copy(fontFeatureSettings = "tnum"),
            color = if (index < 3) colors.accent else colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(26.dp),
        )
        Cover(ranked.track.thumbnail, Modifier.padding(start = 8.dp).size(40.dp).pressable(scale = 0.94f, onClick = onClick), corner = 5.dp, requestSize = RowCoverSize)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            AmText(ranked.track.title, style = AmTheme.type.body, maxLines = 1)
            AmText(ranked.track.artists, style = AmTheme.type.footnote, color = colors.textSecondary, maxLines = 1)
        }
        AmText("${ranked.plays}×", style = AmTheme.type.subhead.copy(fontFeatureSettings = "tnum"), color = colors.textSecondary)
    }
}

@Composable
private fun ArtistStrip(artists: List<RankedArtist>) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val list = rememberLazyListState()
    ScrollRow(list, arrowTop = 48.dp) {
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            itemsIndexed(artists, key = { _, artist -> artist.name }) { index, artist ->
                val open = artist.artistId?.let { id -> Modifier.pressable(label = artist.name) { actions.navigate(ArtistRoute(id, artist.name, null)) } } ?: Modifier
                Column(Modifier.width(132.dp).then(open), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Cover(artist.cover, Modifier.size(132.dp), circle = true, requestSize = TileCoverSize, elevated = true)
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.background)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(if (index < 3) colors.accent else colors.surfaceHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            AmText("${index + 1}", style = AmTheme.type.footnote.copy(fontWeight = FontWeight.Bold), color = if (index < 3) Color.White else colors.text)
                        }
                    }
                    AmText(artist.name, style = AmTheme.type.subhead, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    AmText("${artist.plays} ${counted(artist.plays, "écoute", "play")}", style = AmTheme.type.footnote, color = colors.textSecondary, maxLines = 1)
                }
            }
        }
    }
}
