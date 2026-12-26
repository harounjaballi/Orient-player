package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SmartSearch
import com.example.core.i18n.tr
import com.example.data.local.LiveChannelEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.ui.theme.LineBlue
import com.example.ui.theme.SelectedBorder
import com.example.ui.theme.SoftText
import com.example.ui.theme.VioletLight
import com.example.ui.theme.usesRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TYPING_PAUSE_MS = 200L

/** Résultats de [query]. [isDone] est faux tant que la frappe ou la recherche n'est pas finie. */
internal class SearchResults<T>(val query: String, val items: List<T>, val isDone: Boolean)

/**
 * Cherche [query] hors de l'écran, après une courte pause dans la frappe : parcourir un très grand catalogue
 * à chaque lettre bloquerait la télécommande. Une recherche vide rend toute la liste.
 */
@Composable
internal fun <T> searched(items: List<T>, query: String, find: (SmartSearch, List<T>, () -> Unit) -> List<T>): SearchResults<T> {
    var found by remember { mutableStateOf(SearchResults("", emptyList<T>(), isDone = true)) }
    LaunchedEffect(items, query) {
        if (query.isBlank()) {
            found = SearchResults("", emptyList(), isDone = true)
            return@LaunchedEffect
        }
        if (query != found.query) delay(TYPING_PAUSE_MS)
        val matches = withContext(Dispatchers.Default) { find(SmartSearch(query), items) { ensureActive() } }
        found = SearchResults(query, matches, isDone = true)
    }
    return when {
        query.isBlank() -> SearchResults("", items, isDone = true)
        found.query == query -> found
        // Pendant la frappe, les résultats précédents restent affichés.
        found.query.isEmpty() -> SearchResults("", items, isDone = false)
        else -> SearchResults(found.query, found.items, isDone = false)
    }
}

internal fun findChannels(search: SmartSearch, items: List<LiveChannelEntity>, checkActive: () -> Unit) =
    search.find(items, { it.name }, { listOf(it.category, it.currentProgramTitle) }, { it.channelNumber }, checkActive)

internal fun findMovies(search: SmartSearch, items: List<VodMovieEntity>, checkActive: () -> Unit) =
    search.find(items, { it.title }, { listOf(it.category, it.genre, it.cast, it.director, if (it.year > 0) "${it.year}" else "") }, checkActive = checkActive)

internal fun findSeries(search: SmartSearch, items: List<SeriesEntity>, checkActive: () -> Unit) =
    search.find(items, { it.title }, { listOf(it.category, it.genre, if (it.year > 0) "${it.year}" else "") }, checkActive = checkActive)

/** Bouquets qui contiennent des résultats, avec leur nombre, pour affiner une recherche. Les plus fournis d'abord. */
internal fun <T> resultCategories(results: List<T>, categoryOf: (T) -> String): List<OrientCategory> =
    results.groupingBy(categoryOf).eachCount().entries.sortedByDescending { it.value }.map { OrientCategory(it.key, it.value) }

/** Champ de recherche d'une rubrique, au-dessus de sa [list]. OK du clavier mène au premier résultat, Retour efface la recherche. */
@Composable
internal fun SectionSearchField(query: String, isDone: Boolean, placeholder: String, list: FocusRequester, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val remote = usesRemote()
    val keyboard = LocalSoftwareKeyboardController.current
    var goToResults by remember { mutableStateOf(false) }
    LaunchedEffect(goToResults, isDone) {
        if (goToResults && isDone) {
            delay(120) // le temps d'afficher les résultats
            runCatching { list.requestFocus() }
            goToResults = false
        }
    }
    BackHandler(enabled = query.isNotEmpty()) {
        onChange("")
        if (remote) goToResults = true
    }
    TvEditable(PanelShape, modifier.fillMaxWidth()) { field ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(PanelShape)
                .background(PanelBrush)
                .border(1.dp, if (query.isEmpty()) LineBlue.copy(alpha = 0.7f) else SelectedBorder, PanelShape)
                .padding(start = 11.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = VioletLight, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(VioletLight),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    if (remote) goToResults = true
                }),
                decorationBox = { input ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Label(placeholder, 13.sp, color = SoftText)
                        input()
                    }
                },
                modifier = field
                    .weight(1f)
                    .testTag("section_search")
            )
            // À la télécommande, Retour efface la recherche.
            if (query.isNotEmpty() && !remote) Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .tvClickable(PanelShape) { onChange("") }
                    .testTag("section_search_clear")
            ) { Icon(Icons.Default.Clear, contentDescription = tr("Effacer"), tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
    }
}
