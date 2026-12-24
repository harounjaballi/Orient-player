package com.example.ui.screens

import androidx.compose.ui.focus.focusProperties
import com.example.ui.theme.usesRemote
import com.example.core.i18n.tr
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.LiveChannelEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.remote.RadioStation
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientBrandPurple
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGold
import com.example.ui.theme.OrientTurquoise

@Composable
fun GlobalSearchScreen(
    searchQuery: String,
    channels: List<LiveChannelEntity>,
    movies: List<VodMovieEntity>,
    seriesList: List<SeriesEntity>,
    radios: List<RadioStation>,
    onSearchChange: (String) -> Unit,
    onPlayChannel: (LiveChannelEntity) -> Unit,
    onOpenMovie: (VodMovieEntity) -> Unit,
    onOpenSeries: (SeriesEntity) -> Unit,
    onPlayRadio: (RadioStation) -> Unit
) {
    // Le filtre attend la fin de la frappe : avec un gros catalogue, filtrer à chaque lettre bloque le clavier.
    var query by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) delay(300)
        query = searchQuery
    }
    val matchedChannels = remember(channels, query) {
        if (query.isBlank()) channels.take(6)
        else channels.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.currentProgramTitle.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true)
        }
    }
    val matchedMovies = remember(movies, query) {
        if (query.isBlank()) movies.take(20)
        else movies.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.genre.contains(query, ignoreCase = true)
        }
    }
    val matchedSeries = remember(seriesList, query) {
        if (query.isBlank()) seriesList.take(20)
        else seriesList.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.genre.contains(query, ignoreCase = true)
        }
    }
    val matchedRadios = remember(radios, query) {
        if (query.isBlank()) radios.take(4)
        else radios.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.genre.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("global_search_screen")
    ) {
        TvEditable(RoundedCornerShape(14.dp)) { field -> OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = OrientBrandPurple)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    // Au doigt seulement : à la télécommande, cette croix bloquerait la descente vers les résultats.
                    val remote = usesRemote()
                    IconButton(onClick = { onSearchChange("") }, modifier = Modifier.focusProperties { canFocus = !remote }) {
                        Icon(Icons.Default.Clear, contentDescription = tr("Effacer"), tint = Color.White)
                    }
                }
            },
            placeholder = {
                Text(tr("Tapez le nom d'une chaîne TV, d'un film, d'une série ou d'une radio…"))
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = OrientBrandPurple,
                unfocusedBorderColor = OrientBorderBlue,
                focusedContainerColor = OrientDeepNavy,
                unfocusedContainerColor = OrientDeepNavy
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = field
                .fillMaxWidth()
                .testTag("search_screen_input")
        ) }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (matchedChannels.isNotEmpty()) {
                item {
                    Text(
                        text = tr("TV en direct (%1)", matchedChannels.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(matchedChannels, key = { "s_ch_${it.id}" }) { ch ->
                            Surface(
                                color = OrientDeepNavy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .width(220.dp)
                                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(12.dp))
                                    .clickable { onPlayChannel(ch) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = ch.logoUrl,
                                        contentDescription = ch.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ch.currentProgramTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OrientTurquoise,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (matchedMovies.isNotEmpty()) {
                item {
                    Text(
                        text = tr("Films (%1)", matchedMovies.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(matchedMovies, key = { "s_mv_${it.id}" }) { movie ->
                            Box(modifier = Modifier.width(145.dp)) {
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onOpenMovie(movie) },
                                    onToggleFavorite = {}
                                )
                            }
                        }
                    }
                }
            }

            if (matchedSeries.isNotEmpty()) {
                item {
                    Text(
                        text = tr("Séries (%1)", matchedSeries.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(matchedSeries, key = { "s_sr_${it.id}" }) { series ->
                            Box(modifier = Modifier.width(150.dp)) {
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onOpenSeries(series) },
                                    onToggleFavorite = {}
                                )
                            }
                        }
                    }
                }
            }

            if (matchedRadios.isNotEmpty()) {
                item {
                    Text(
                        text = tr("Radios (%1)", matchedRadios.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(matchedRadios, key = { "s_rd_${it.id}" }) { radio ->
                            Button(
                                onClick = { onPlayRadio(radio) },
                                colors = ButtonDefaults.buttonColors(containerColor = OrientDeepNavy),
                                modifier = Modifier.border(1.dp, OrientGold, RoundedCornerShape(24.dp))
                            ) {
                                Icon(Icons.Default.Radio, contentDescription = null, tint = OrientGold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(radio.name, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
