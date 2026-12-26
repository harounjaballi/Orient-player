package com.example.ui.screens

import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import com.example.core.i18n.AppText
import com.example.ui.theme.OrientColors
import com.example.ui.theme.Blue
import com.example.core.i18n.tr
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import coil.compose.AsyncImage
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import com.example.ui.theme.OrientTurquoiseGlow
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.ContinueItem
import com.example.data.remote.imageSize
import com.example.ui.theme.PanelBlue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ui.viewmodel.RecommendedMediaItem
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeCategoryCardSpec(
    val index: Int,
    val title: String,
    val subtitle: String,
    val targetTab: OrientNavTab,
    @DrawableRes val artworkRes: Int
)

@Composable
fun HomeHubScreen(
    selectedCardIndex: Int,
    recommendedItems: List<RecommendedMediaItem>,
    continueItems: List<ContinueItem>,
    onContinue: (ContinueItem) -> Unit,
    activePlaylistName: String?,
    virtualMac: String,
    onFocusCard: (Int) -> Unit,
    onSelectCard: (Int, OrientNavTab) -> Unit,
    onChoosePlaylist: () -> Unit,
    onAddPlaylist: () -> Unit,
    onPlayRecommended: (RecommendedMediaItem) -> Unit,
    onSeeAllRecommended: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenMacDialog: () -> Unit
) {
    val categoryCards = remember {
        listOf(
            HomeCategoryCardSpec(
                index = 0,
                title = "TV en direct",
                subtitle = "Chaînes TV",
                targetTab = OrientNavTab.LIVE_TV,
                artworkRes = R.drawable.card_art_live_tv
            ),
            HomeCategoryCardSpec(
                index = 1,
                title = "Films",
                subtitle = "Derniers ajouts",
                targetTab = OrientNavTab.MOVIES,
                artworkRes = R.drawable.card_art_movies
            ),
            HomeCategoryCardSpec(
                index = 2,
                title = "Séries",
                subtitle = "Vos séries préférées",
                targetTab = OrientNavTab.SERIES,
                artworkRes = R.drawable.card_art_series
            ),
            HomeCategoryCardSpec(
                index = 3,
                title = "Radios",
                subtitle = "Toutes les radios",
                targetTab = OrientNavTab.RADIOS,
                artworkRes = R.drawable.card_art_radios
            ),
            HomeCategoryCardSpec(
                index = 4,
                title = "Favoris",
                subtitle = "Vos contenus",
                targetTab = OrientNavTab.FAVORITES,
                artworkRes = R.drawable.card_art_favorites
            ),
            HomeCategoryCardSpec(
                index = 5,
                title = "Recherche",
                subtitle = "Trouvez facilement",
                targetTab = OrientNavTab.SEARCH,
                artworkRes = R.drawable.card_art_search
            )
        )
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Téléphone : textes réduits pour garder une ligne et laisser leur hauteur aux affiches.
    val narrow = LocalConfiguration.current.screenWidthDp < 860
    val firstCard = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstCard.requestFocus() } }

    var currentTimeStr by remember { mutableStateOf("") }
    var currentDateStr by remember { mutableStateOf("") }

    LaunchedEffect(AppText.language) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val dateFmt = SimpleDateFormat("EEE d MMM yyyy", AppText.locale)
        while (true) {
            val now = Date()
            currentTimeStr = timeFmt.format(now)
            val formattedDate = dateFmt.format(now).replaceFirstChar { it.uppercase() }
            currentDateStr = formattedDate
            delay(15_000L)
        }
    }

    @Composable
    fun CategoryCards() {
        // 3. THE 6 CATEGORY CARDS ROW (Electric Blue & Turquoise Active Focus Glow)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            categoryCards.forEach { card ->
                val isSelected = selectedCardIndex == card.index
                val scale by animateFloatAsState(
                    targetValue = if (isSelected) 1.03f else 1.0f,
                    label = "cardScale"
                )

                Box(
                    modifier = Modifier
                        .weight(if (isSelected) 1.12f else 1f)
                        .fillMaxHeight()
                        .scale(scale)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(14.dp),
                                        ambientColor = OrientTurquoise,
                                        spotColor = OrientElectricBlue
                                    )
                                    .border(
                                        width = 2.2.dp,
                                        brush = OrientGradients.ActiveBorderBrush,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                            } else {
                                Modifier.border(
                                    width = 1.dp,
                                    color = OrientBorderBlue,
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (isSelected) Modifier.focusRequester(firstCard) else Modifier)
                        .onFocusChanged { if (it.isFocused) onFocusCard(card.index) }
                        .clickable { onSelectCard(card.index, card.targetTab) }
                        .testTag("home_card_${card.targetTab.name}")
                ) {
                    Image(
                        painter = painterResource(id = card.artworkRes),
                        colorFilter = OrientColors.palette.artFilter,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Le texte est dessiné par l'app pour suivre la langue ; l'image garde l'icône et la flèche.
                    Column(
                        modifier = Modifier
                            .align(AbsoluteAlignment.TopLeft)
                            .padding(top = 61.dp)
                            .fillMaxWidth(0.88f)
                            .absolutePadding(left = if (narrow) 9.dp else 13.dp)
                    ) {
                        Text(
                            tr(card.title), color = Color.White, fontSize = if (narrow) 11.5.sp else 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Left, modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            tr(card.subtitle), color = Color.White.copy(alpha = 0.85f), fontSize = if (narrow) 7.5.sp else 9.sp, lineHeight = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Left, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun MostWatched() {
        // 4. "Les plus regardés" SECTION (nouveautés tant que rien n'a été regardé) + Electric Blue/Turquoise Pill "Voir tout >"
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(OrientGradients.PrimaryButtonBrush)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (recommendedItems.any { it.views == 0 }) tr("Nouveautés") else tr("Les plus regardés"),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(OrientGradients.CardActiveSurfaceBrush)
                        .border(1.dp, OrientTurquoiseGlow.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable { onSeeAllRecommended() }
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .testTag("see_all_recommended_btn")
                ) {
                    Text(
                        text = tr("Voir tout"),
                        color = OrientTurquoise,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = tr("Voir tout"),
                        tint = OrientTurquoise,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (recommendedItems.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, OrientBorderBlue, RoundedCornerShape(10.dp))
                        .clickable { if (activePlaylistName == null) onAddPlaylist() else onChoosePlaylist() }
                        .padding(horizontal = 20.dp)
                        .testTag("home_add_playlist"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activePlaylistName == null) tr("Ajoutez une playlist pour voir ici vos films et séries")
                        else tr("Cette playlist ne contient ni film ni série"),
                        color = OrientTextSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            if (recommendedItems.isNotEmpty()) LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(recommendedItems, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1.02f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = 1.dp,
                                color = OrientBorderBlue,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onPlayRecommended(item) }
                            .testTag("rec_poster_${item.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.posterUrl.isEmpty()) Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 4,
                            modifier = Modifier.padding(8.dp)
                        )
                        AsyncImage(
                            model = item.posterUrl.imageSize("w342"),
                            contentDescription = "${item.title} (${item.categoryBadge})",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OrientGradients.BackgroundVerticalBrush)
            .testTag("home_hub_screen")
    ) {
        // Top-Right Cinema Artwork Backdrop blended into the Deep Navy & Obsidian Black background
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .fillMaxHeight(0.45f)
                .align(Alignment.TopEnd)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_orient_hero_cinema),
                colorFilter = OrientColors.palette.artFilter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isRtl) Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.72f to OrientDeepNavy.copy(alpha = 0.55f),
                            1.0f to OrientMidnightDark
                        ) else Brush.horizontalGradient(
                            0.0f to OrientMidnightDark,
                            0.28f to OrientDeepNavy.copy(alpha = 0.55f),
                            1.0f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.70f to Color.Transparent,
                            1.0f to OrientMidnightDark
                        )
                    )
            )
        }

        // Main Foreground Content Column
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. TOP BAR: Orient Player Logo + Tagline on Left | MAC Gradient Pill + Wi-Fi + Clock + Date + Settings on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onOpenMacDialog() }
                        .testTag("brand_logo_header")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_orient_brand_logo),
                        contentDescription = "Orient Player Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        BrandName(26.sp, OrientGradients.PrimaryButtonBrush)
                        Text(
                            text = "BEYOND THE SCREEN",
                            color = OrientTextSecondary,
                            fontSize = 9.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Right Status Area: Active Electric Blue/Turquoise MAC Badge | Wi-Fi | Clock | Date | Settings
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(OrientGradients.CardActiveSurfaceBrush)
                            .border(
                                width = 1.dp,
                                brush = OrientGradients.ActiveBorderBrush,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onOpenMacDialog() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("home_mac_pill")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = tr("MAC Virtuelle"),
                                tint = OrientTurquoise,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = virtualMac,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = tr("Wi-Fi Connecté"),
                        tint = OrientTurquoise,
                        modifier = Modifier.size(18.dp)
                    )

                    Text(
                        text = "|",
                        color = OrientBorderBlue,
                        fontSize = 16.sp
                    )

                    Text(
                        text = currentTimeStr,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = currentDateStr,
                        color = OrientTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    IconButton(
                        onClick = onOpenRemote,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelBlue)
                            .testTag("home_remote_btn")
                    ) {
                        Icon(Icons.Default.PhoneAndroid, contentDescription = tr("Utiliser le téléphone comme télécommande"), tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(1.dp))

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OrientGradients.PrimaryButtonBrush)
                            .testTag("home_settings_gear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = tr("Paramètres"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 2. HERO HEADLINE ("Le meilleur du divertissement" + Electric Blue/Turquoise Gradient Bar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Le meilleur du divertissement"),
                        color = Color.White,
                        fontSize = if (narrow) 17.sp else 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tr("Films • Séries • TV en direct • Radios"),
                        color = OrientTextSecondary,
                        fontSize = if (narrow) 11.sp else 13.sp,
                        maxLines = 1,
                        fontWeight = FontWeight.Normal
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(OrientGradients.PrimaryButtonBrush)
                    )
                }
                // Playlist affichée, à changer à tout moment, et ajout direct
                if (activePlaylistName != null) {
                    PillButton(
                        activePlaylistName, Icons.AutoMirrored.Filled.PlaylistPlay, primary = false,
                        modifier = Modifier.widthIn(max = if (narrow) 170.dp else 230.dp).testTag("home_choose_playlist"), onClick = onChoosePlaylist
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                PillButton(
                    tr("Ajouter une playlist"), Icons.Default.Add, primary = true,
                    modifier = Modifier.testTag("home_add_playlist_btn"), onClick = onAddPlaylist
                )
            }

            if (continueItems.isEmpty()) {
                CategoryCards()
                MostWatched()
            } else Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)
            ) {
                CategoryCards()
                ContinueWatching(continueItems, onContinue)
                MostWatched()
            }
        }
    }
}

/** Films interrompus et séries en cours : un appui reprend la lecture où elle s'est arrêtée. */
@Composable
private fun ContinueWatching(items: List<ContinueItem>, onContinue: (ContinueItem) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier = Modifier.fillMaxWidth().testTag("continue_watching")) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            Box(modifier = Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(OrientGradients.PrimaryButtonBrush))
            Spacer(modifier = Modifier.width(8.dp))
            Text(tr("Continuer à regarder"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        LazyRow(modifier = Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .width(248.dp)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(PanelBlue)
                        .border(1.dp, OrientBorderBlue, shape)
                        .clickable { onContinue(item) }
                        .testTag("continue_${item.id}")
                ) {
                    Artwork(item.posterUrl.imageSize("w342"), item.title, Modifier.fillMaxHeight().aspectRatio(0.7f))
                    Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(item.title, color = Color.White, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (item.episode != null) Text(
                                "S${item.episode.seasonNumber} E${item.episode.episodeNumber} • ${item.episode.title}",
                                color = OrientTextSecondary, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                when {
                                    item.remainingMinutes > 0L -> tr("Reste %1 min", item.remainingMinutes)
                                    item.episode != null && item.positionMs == 0L -> tr("Épisode suivant")
                                    else -> tr("Reprendre")
                                },
                                color = OrientTurquoise, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1
                            )
                            ProgressLine(item.progress, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}
