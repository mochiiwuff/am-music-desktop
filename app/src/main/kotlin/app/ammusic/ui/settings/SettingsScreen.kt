package app.ammusic.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ammusic.audio.AudioDevices
import app.ammusic.data.AccountStore
import app.ammusic.data.AppDirs
import app.ammusic.data.Backup
import app.ammusic.data.CacheChoicesMb
import app.ammusic.data.EqualizerPresets
import app.ammusic.data.Settings
import app.ammusic.data.UserSettings
import app.ammusic.data.downloads.DownloadRepository
import app.ammusic.data.library.LibraryRepository
import app.ammusic.platform.Startup
import app.ammusic.playback.AudioCache
import app.ammusic.playback.PlayerController
import app.ammusic.ui.EqualizerRoute
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.LocalAccount
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.PillButton
import app.ammusic.ui.components.PromptRequest
import app.ammusic.ui.components.SegmentedControl
import app.ammusic.ui.components.Switch
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.library.storageSize
import app.ammusic.ui.theme.AccentChoices
import app.ammusic.ui.theme.AmGround
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.stream.AudioQuality
import app.ammusic.youtube.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.FileDialog
import java.io.File
import java.net.URI

const val AppVersion = "1.0.0"

private val ThemeLabels get() = listOf(tr("Système", "System"), tr("Sombre", "Dark"), tr("Clair", "Light"))
private val LanguageCodes = listOf("", "fr", "en")
private val LanguageLabels get() = listOf(tr("Système", "System"), "Français", "English")
private val QualityLabels get() = listOf("Auto", tr("Haute", "High"), tr("Éco", "Saver"))
private val SizeLabels get() = listOf(tr("Petit", "Small"), tr("Moyen", "Medium"), tr("Grand", "Large"))
private val CrossfadeSeconds = listOf(0, 3, 6, 9, 12)
private val CrossfadeLabels get() = listOf(tr("Non", "Off"), "3 s", "6 s", "9 s", "12 s")
private val SleepMinutes = listOf(null, 15, 30, 60)
private val SleepLabels get() = listOf(tr("Non", "Off"), "15 min", "30 min", "1 h")

class SettingsViewModel(
    private val player: PlayerController,
    private val library: LibraryRepository,
    private val downloads: DownloadRepository,
    private val cache: AudioCache,
    private val backup: Backup,
    private val account: AccountStore,
) : ViewModel() {
    val sleep = player.sleep
    val downloadBytes = downloads.bytes
    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()
    private val _devices = MutableStateFlow(emptyList<String>())
    val devices: StateFlow<List<String>> = _devices.asStateFlow()

    init {
        measureCache()
        viewModelScope.launch { _devices.value = withContext(Dispatchers.IO) { runCatching { AudioDevices.names() }.getOrDefault(emptyList()) } }
    }

    fun update(change: Settings.() -> Settings) = UserSettings.update(change)

    fun sleepIn(minutes: Int?) = player.sleepIn(minutes)

    fun sleepAtEndOfTrack(enabled: Boolean) = if (enabled) player.sleepAtEndOfTrack() else player.sleepIn(null)

    fun clearHistory() = library.clearHistory()

    fun clearPlays() = library.clearPlays()

    fun removeDownloads() = downloads.removeAll()

    fun signOut() {
        viewModelScope.launch { account.signOut() }
    }

    fun exportTo(window: ComposeWindow?) {
        val dialog = FileDialog(window, tr("Exporter une sauvegarde", "Export a backup"), FileDialog.SAVE).apply { file = backup.suggestedName() }
        dialog.isVisible = true
        val name = dialog.file ?: return
        val target = File(dialog.directory, if (name.endsWith(".json")) name else "$name.json")
        viewModelScope.launch {
            backup.export(target).fold(
                onSuccess = { library.announce(tr("Sauvegarde enregistrée", "Backup saved")) },
                onFailure = { library.announce(tr("La sauvegarde a échoué", "Backup failed")) },
            )
        }
    }

    fun importFrom(window: ComposeWindow?) {
        val dialog = FileDialog(window, tr("Restaurer une sauvegarde", "Restore a backup"), FileDialog.LOAD).apply { setFilenameFilter { _, name -> name.endsWith(".json") } }
        dialog.isVisible = true
        val name = dialog.file ?: return
        viewModelScope.launch {
            backup.import(File(dialog.directory, name)).fold(
                onSuccess = { summary ->
                    library.announce(tr("Restauré : ${summary.playlists} playlists, ${summary.liked} titres aimés", "Restored: ${summary.playlists} playlists, ${summary.liked} liked songs"))
                },
                onFailure = { library.announce(tr("Ce fichier n'a pas pu être lu", "This file could not be read")) },
            )
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { cache.clear(keep = player.state.value.track?.id) }
            measureCache()
        }
    }

    private fun measureCache() {
        viewModelScope.launch { _cacheBytes.value = withContext(Dispatchers.IO) { cache.bytes } }
    }
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, window: ComposeWindow?) {
    val actions = LocalActions.current
    val account = LocalAccount.current
    val settings by UserSettings.state.collectAsState()
    val sleep by viewModel.sleep.collectAsState()
    val downloadBytes by viewModel.downloadBytes.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val devices by viewModel.devices.collectAsState()
    var startup by remember { mutableStateOf(Startup.enabled) }

    Page(title = tr("Réglages", "Settings")) {
        item(key = "body") {
            Column(Modifier.padding(horizontal = PagePadding).padding(top = 8.dp).widthIn(max = 760.dp).fillMaxWidth()) {
                AccountCard(account?.name, account?.email, account?.avatar, onSignIn = actions.signIn) {
                    actions.prompt(
                        PromptRequest(
                            title = tr("Se déconnecter ?", "Sign out?"),
                            confirm = tr("Se déconnecter", "Sign out"),
                            message = tr("Votre bibliothèque restera sur votre compte.", "Your library stays on your account."),
                            destructive = true,
                            onConfirm = { viewModel.signOut() },
                        ),
                    )
                }

                Group(tr("Apparence", "Appearance")) {
                    Line(tr("Thème", "Theme")) { SegmentedControl(ThemeLabels, settings.theme, Modifier.width(260.dp)) { value -> viewModel.update { copy(theme = value) } } }
                    Line(tr("Couleur d'accent", "Accent color")) { Swatches(settings.accent) { value -> viewModel.update { copy(accent = value) } } }
                    Line(tr("Langue", "Language")) {
                        SegmentedControl(LanguageLabels, LanguageCodes.indexOf(settings.language).coerceAtLeast(0), Modifier.width(260.dp)) { value ->
                            viewModel.update { copy(language = LanguageCodes[value]) }
                        }
                    }
                }

                Group(tr("Lecture", "Playback")) {
                    Line(tr("Qualité audio", "Audio quality")) {
                        SegmentedControl(QualityLabels, settings.quality.ordinal, Modifier.width(240.dp)) { value -> viewModel.update { copy(quality = AudioQuality.entries[value]) } }
                    }
                    Line(tr("Sortie audio", "Audio output")) {
                        var anchor by remember { mutableStateOf(Offset.Zero) }
                        PillButton(
                            text = settings.outputDevice ?: tr("Par défaut", "Default"),
                            icon = AmIcons.AudioOutput,
                            modifier = Modifier.widthIn(max = 300.dp).onGloballyPositioned { anchor = it.positionInWindow() + Offset(0f, it.size.height + 4f) },
                            onClick = {
                                val entries = listOf(MenuEntry.Action(tr("Par défaut", "Default"), if (settings.outputDevice == null) AmIcons.Check else null) { viewModel.update { copy(outputDevice = null) } }) +
                                    devices.filterNot { it.startsWith("Primary") || it.startsWith("Pilote de capture") }.map { name ->
                                        MenuEntry.Action(name, if (settings.outputDevice == name) AmIcons.Check else null) { viewModel.update { copy(outputDevice = name) } }
                                    }
                                actions.showMenu(entries, anchor)
                            },
                        )
                    }
                    Line(tr("Enchaîner avec des titres similaires", "Keep playing similar songs")) { Switch(settings.autoplay) { value -> viewModel.update { copy(autoplay = value) } } }
                    Line(tr("Égaliseur", "Equalizer"), detail = equalizerLabel(settings.eqPreset)) {
                        PillButton(tr("Régler", "Adjust"), icon = AmIcons.Sliders, onClick = { actions.navigate(EqualizerRoute) })
                    }
                    Line(tr("Volume égal entre les titres", "Even out volume between songs")) { Switch(settings.normalizeVolume) { value -> viewModel.update { copy(normalizeVolume = value) } } }
                    Line(tr("Fondu enchaîné", "Crossfade")) {
                        SegmentedControl(CrossfadeLabels, CrossfadeSeconds.indexOf(settings.crossfadeSeconds).coerceAtLeast(0), Modifier.width(300.dp)) { value ->
                            viewModel.update { copy(crossfadeSeconds = CrossfadeSeconds[value]) }
                        }
                    }
                    Line(tr("Passer les passages sans musique", "Skip non-music parts"), detail = tr("Avec SponsorBlock, pour les clips.", "Uses SponsorBlock, for music videos.")) {
                        Switch(settings.skipSegments) { value -> viewModel.update { copy(skipSegments = value) } }
                    }
                }

                Group(tr("Minuteur de sommeil", "Sleep timer")) {
                    Line(tr("Arrêter la musique dans", "Stop the music in")) {
                        SegmentedControl(SleepLabels, SleepMinutes.indexOf(sleep.minutes).coerceAtLeast(0), Modifier.width(300.dp)) { viewModel.sleepIn(SleepMinutes[it]) }
                    }
                    Line(tr("Arrêter à la fin du titre", "Stop when the song ends")) { Switch(sleep.endOfTrack, onChange = viewModel::sleepAtEndOfTrack) }
                }

                Group(tr("Paroles", "Lyrics")) {
                    Line(tr("Taille du texte", "Text size")) { SegmentedControl(SizeLabels, settings.lyricsSize, Modifier.width(260.dp)) { value -> viewModel.update { copy(lyricsSize = value) } } }
                    Line(tr("Suivre les paroles mot à mot", "Follow lyrics word by word")) { Switch(settings.wordByWord) { value -> viewModel.update { copy(wordByWord = value) } } }
                    Line(tr("Traduire les paroles", "Translate lyrics"), detail = tr("Avec Google Traduction.", "Uses Google Translate.")) {
                        Switch(settings.translateLyrics) { value -> viewModel.update { copy(translateLyrics = value) } }
                    }
                }

                Group(tr("Fenêtre", "Window")) {
                    Line(tr("Fermer dans la zone de notification", "Close to the notification area"), detail = tr("La musique continue quand la fenêtre est fermée.", "Music keeps playing when the window is closed.")) {
                        Switch(settings.closeToTray) { value -> viewModel.update { copy(closeToTray = value) } }
                    }
                    if (Startup.available) {
                        Line(tr("Lancer au démarrage de Windows", "Start with Windows")) {
                            Switch(startup) { value ->
                                Startup.enabled = value
                                startup = Startup.enabled
                            }
                        }
                    }
                }

                Group(tr("Historique", "History"), footer = tr("Connecté, les titres écoutés plus de 30 s rejoignent l'historique YouTube Music et améliorent vos recommandations.", "When signed in, songs played for more than 30 s go to your YouTube Music history and improve your recommendations.")) {
                    Line(tr("Mettre l'historique en pause", "Pause history")) { Switch(settings.historyPaused) { value -> viewModel.update { copy(historyPaused = value) } } }
                    Line(tr("Envoyer mes écoutes à mon compte", "Send my plays to my account")) { Switch(settings.sendHistory) { value -> viewModel.update { copy(sendHistory = value) } } }
                    Line(tr("Effacer l'historique", "Clear history")) { PillButton(tr("Effacer", "Clear"), onClick = viewModel::clearHistory) }
                    Line(tr("Remettre le récap à zéro", "Reset recap")) { PillButton(tr("Remettre à zéro", "Reset"), onClick = viewModel::clearPlays) }
                }

                Group(tr("Téléchargements et stockage", "Downloads and storage")) {
                    Line(tr("Titres téléchargés", "Downloaded songs"), detail = storageSize(downloadBytes)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(tr("Ouvrir le dossier", "Open folder"), icon = AmIcons.Folder, onClick = { openFolder(AppDirs.downloads) })
                            PillButton(tr("Tout supprimer", "Remove all"), onClick = viewModel::removeDownloads)
                        }
                    }
                    Line(tr("Limite du cache audio", "Audio cache limit")) {
                        SegmentedControl(CacheChoicesMb.map { storageSize(it * 1024L * 1024L) }, CacheChoicesMb.indexOf(settings.cacheMb).coerceAtLeast(0), Modifier.width(300.dp)) { value ->
                            viewModel.update { copy(cacheMb = CacheChoicesMb[value]) }
                        }
                    }
                    Line(tr("Cache audio", "Audio cache"), detail = storageSize(cacheBytes)) { PillButton(tr("Vider", "Clear"), onClick = viewModel::clearCache) }
                }

                Group(tr("Sauvegarde", "Backup"), footer = tr("Playlists sans compte, titres aimés, historique, récap et réglages. Compatible avec AM Music sur Android.", "Playlists without an account, liked songs, history, recap and settings. Works with AM Music on Android.")) {
                    Line(tr("Exporter dans un fichier", "Export to a file")) { PillButton(tr("Exporter…", "Export…"), onClick = { viewModel.exportTo(window) }) }
                    Line(tr("Restaurer une sauvegarde", "Restore a backup")) { PillButton(tr("Restaurer…", "Restore…"), onClick = { viewModel.importFrom(window) }) }
                }

                Group(tr("À propos", "About")) {
                    Line("AM Music", detail = tr("Version $AppVersion · licence GPL-3.0", "Version $AppVersion · GPL-3.0 license")) {
                        PillButton("GitHub", onClick = { openLink("https://github.com/mochiiwuff/am-music-desktop") })
                    }
                    Line(tr("Journal de l'appli", "App log"), detail = tr("Utile pour signaler un problème.", "Useful when reporting a problem.")) {
                        PillButton(tr("Ouvrir le dossier", "Open folder"), icon = AmIcons.Folder, onClick = { openFolder(AppDirs.local) })
                    }
                }
            }
        }
    }
}

fun openFolder(folder: File) {
    runCatching { Desktop.getDesktop().open(folder.apply { mkdirs() }) }
}

fun openLink(url: String) {
    runCatching { Desktop.getDesktop().browse(URI(url)) }
}

private fun equalizerLabel(preset: String): String = when (preset) {
    "off" -> tr("Désactivé", "Off")
    "custom" -> tr("Personnalisé", "Custom")
    else -> EqualizerPresets.firstOrNull { it.id == preset }?.label ?: tr("Désactivé", "Off")
}

@Composable
private fun Group(title: String, footer: String? = null, content: @Composable () -> Unit) {
    val colors = AmTheme.colors
    val cuts = remember { mutableStateListOf<Int>() }
    Column(Modifier.padding(top = 26.dp)) {
        AmText(title, style = AmTheme.type.headline, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Layout(
            content = content,
            modifier = Modifier
                .fillMaxWidth()
                .clip(ContinuousShape(16.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, ContinuousShape(16.dp))
                .drawBehind {
                    val start = 16.dp.toPx()
                    cuts.forEach { y -> drawLine(colors.hairline, Offset(start, y - 0.5f), Offset(size.width, y - 0.5f), 1f) }
                },
        ) { measurables, constraints ->
            val rows = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
            layout(constraints.maxWidth, rows.sumOf { it.height }) {
                val next = ArrayList<Int>()
                var y = 0
                rows.forEach { row ->
                    if (row.height > 0 && y > 0) next += y
                    row.place(0, y)
                    y += row.height
                }
                if (next != cuts) {
                    cuts.clear()
                    cuts.addAll(next)
                }
            }
        }
        if (footer != null) AmText(footer, style = AmTheme.type.footnote, color = colors.textSecondary, modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp))
    }
}

@Composable
private fun Line(label: String, detail: String? = null, control: @Composable () -> Unit) {
    val colors = AmTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            AmText(label, style = AmTheme.type.body)
            if (detail != null) AmText(detail, style = AmTheme.type.footnote, color = colors.textSecondary, modifier = Modifier.padding(top = 1.dp))
        }
        control()
    }
}

@Composable
private fun Swatches(selected: Int, onSelect: (Int) -> Unit) {
    val dark = AmTheme.colors.isDark
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentChoices.forEachIndexed { index, accent ->
            val color = accent.on(dark)
            val chosen = index == selected
            val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "ring")
            Box(
                Modifier
                    .size(26.dp)
                    .pressable(scale = 0.85f, label = tr("Couleur ${index + 1}", "Color ${index + 1}")) { onSelect(index) }
                    .clip(CircleShape)
                    .border(2.dp, color.copy(alpha = ring), CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(color),
                contentAlignment = Alignment.Center,
            ) {
                AmIcon(AmIcons.Check, tint = if (color.luminance() > 0.55f) AmGround.LightInk else Color.White, size = 11.dp, modifier = Modifier.graphicsLayer { alpha = ring })
            }
        }
    }
}

@Composable
private fun AccountCard(name: String?, email: String?, avatar: String?, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered) colors.surfaceHigh else colors.surface, AmMotion.hover(), label = "account")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousShape(20.dp))
            .background(background)
            .border(0.5.dp, colors.hairline, ContinuousShape(20.dp))
            .hoverable(source)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatar != null) {
            Cover(avatar, Modifier.size(56.dp), circle = true, requestSize = 160)
        } else {
            Box(Modifier.size(56.dp).clip(CircleShape).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
                AmIcon(AmIcons.User, tint = colors.accent, size = 28.dp)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            AmText(name ?: tr("Compte YouTube Music", "YouTube Music account"), style = AmTheme.type.section.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            AmText(
                text = when {
                    name == null -> tr("Connectez-vous pour retrouver vos playlists, titres aimés et recommandations.", "Sign in to get your playlists, liked songs and recommendations.")
                    else -> email ?: "YouTube Music"
                },
                style = AmTheme.type.subhead,
                color = colors.textSecondary,
                maxLines = 2,
            )
        }
        if (name == null) {
            PillButton(tr("Se connecter", "Sign in"), onClick = onSignIn, filled = true, icon = AmIcons.SignIn)
        } else {
            PillButton(tr("Se déconnecter", "Sign out"), onClick = onSignOut, icon = AmIcons.SignOut)
        }
    }
}
