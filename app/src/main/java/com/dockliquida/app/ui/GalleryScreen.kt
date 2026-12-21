package com.dockliquida.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dockliquida.app.data.Album
import com.dockliquida.app.data.Kind
import com.dockliquida.app.data.SavedDock
import com.dockliquida.app.data.Store
import com.dockliquida.app.data.Wall
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.dockliquida.app.data.GallerySort
import com.dockliquida.app.data.filterWalls
import com.dockliquida.app.data.libraryOrderOf
import com.dockliquida.app.data.sortWalls
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * GalleryScreen.kt — galeria fixa e galeria automática (mesma tela, `kind` diferente), no layout da versão anterior:
 *   • Automática: cartão "Importar da galeria fixa" + Slideshow (até 2 álbuns)
 *   • Raiz: "Meus álbuns" (cartões) e "Wallpapers"   • Dentro de um álbum: ações do álbum + imagens
 *   • Busca por nome, favoritas (♥), ordem (recentes/antigas/nome/minha ordem) e reordenar arrastando
 *   • Álbum "Dia e noite" (só na automática): 2 fotos, a troca alterna entre elas (veja DayNightCard)
 * Corpo em Material 3; vidro só no botão voltar / ação do topo (rolam por cima da grade, com desfoque).
 */
/**
 * Estado vazio da galeria: título curto, uma frase dizendo o que fazer e (se houver) um botão com a ação óbvia.
 * Sem ilustrações: só texto e um botão tonal (Material 3), no mesmo estilo do resto da tela.
 */
@Composable
private fun GalleryEmptyState(title: String, message: String, actionLabel: String?, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null) FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 10.dp).pressScale()) { Text(actionLabel) }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    kind: Kind,
    vm: AppVM,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    bottomPad: Dp,
    initialAlbumId: String? = null,                 // álbum que deve abrir já aberto (ex.: voltando do editor)
    onAlbumChange: (String?) -> Unit = {}           // avisa o AppRoot sempre que o álbum aberto muda
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val allWalls by vm.store.walls.collectAsState()
    val allAlbums by vm.store.albums.collectAsState()
    val sharedDock = vm.prefs.currentSharedDock()
    val order by vm.prefs.rotationOrder.collectAsState()
    val albums = remember(allAlbums, kind) { allAlbums.filter { it.kind == kind } }
    val kindWalls = remember(allWalls, kind) {
        allWalls.filter { it.kind == kind }.sortedByDescending { it.addedAt }
    }
    val wallsByAlbum = remember(kindWalls) { kindWalls.groupBy { it.albumId } }
    var albumId by remember { mutableStateOf(initialAlbumId) }           // null = tela raiz (lista de álbuns)
    // Quem guarda o álbum "de verdade" é o AppRoot; aqui só avisamos a cada mudança (inclusive na primeira composição).
    LaunchedEffect(albumId) { onAlbumChange(albumId) }
    var selected by remember { mutableStateOf(setOf<String>()) }          // seleção por toque longo
    var toDelete by remember { mutableStateOf(setOf<String>()) }          // imagens aguardando confirmação de exclusão
    var dialog by remember { mutableStateOf("") }                         // novo | renomear | mover | apagarAlbum | ""
    var pick by remember { mutableStateOf("") }                           // "" | app | fixed (seletor de imagens do app)
    var applyingId by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }

    val album = albums.firstOrNull { it.id == albumId }
    val albumWallCount = wallsByAlbum[album?.id].orEmpty().size       // total do álbum (sem busca/filtros)
    val phonePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { uris -> vm.importUris(uris, kind, albumId) }
    fun addFromPhone() {
        // O álbum Dia e noite comporta só 2 fotos: se já está cheio, nem abre o seletor.
        if (vm.store.roomIn(albumId) == 0) {
            Toast.makeText(ctx, "Este álbum já tem as 2 fotos (dia e noite). Remova uma para trocar.", Toast.LENGTH_LONG).show()
            return
        }
        phonePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    // Mover as fotos selecionadas para um álbum (ou para "sem álbum"). O Dia e noite só aceita 2.
    fun moveSelectedTo(target: String?) {
        val moved = vm.store.assignAlbum(selected, target)
        if (moved < selected.size) Toast.makeText(ctx, "Só cabem 2 fotos no álbum Dia e noite: $moved movida(s).", Toast.LENGTH_LONG).show()
        selected = emptySet(); dialog = ""
    }

    // ---- busca, favoritas e ordem da galeria ----
    val sortKey by vm.prefs.gallerySort.collectAsState()
    val sortMode = GallerySort.fromKey(sortKey)
    var query by remember { mutableStateOf("") }                        // texto da busca (procura no nome da foto)
    var onlyFav by remember { mutableStateOf(false) }                   // true = mostrar só as favoritas
    val filtering = query.isNotBlank() || onlyFav
    // Mudou a busca, o filtro ou o álbum: limpa a seleção. Senão fotos que saíram da tela continuariam selecionadas e uma
    // ação como "Excluir" atingiria fotos que o usuário não está vendo.
    LaunchedEffect(query, onlyFav, albumId) { selected = emptySet() }
    val wallsById = remember(kindWalls) { kindWalls.associateBy { it.id } }
    val libraryOrder = remember(allWalls) { libraryOrderOf(allWalls) }
    // Na raiz, busca e favoritas olham a galeria INTEIRA (inclusive fotos dentro de álbuns); dentro de um álbum, só ele.
    val pool = remember(kindWalls, wallsByAlbum, album?.id, filtering) {
        when {
            album != null -> wallsByAlbum[album.id].orEmpty()
            filtering -> kindWalls
            else -> wallsByAlbum[null].orEmpty()
        }
    }
    val sorted = remember(pool, query, onlyFav, sortMode, libraryOrder) { sortWalls(filterWalls(pool, query, onlyFav), sortMode, libraryOrder) }

    // ---- reordenar arrastando ----
    var reordering by remember { mutableStateOf(false) }                // true = modo "arraste para reordenar"
    var reorderIds by remember { mutableStateOf(listOf<String>()) }     // a ordem que está sendo montada
    val shown = if (reordering) reorderIds.mapNotNull { wallsById[it] } else sorted

    BackHandler(enabled = reordering || selected.isNotEmpty() || album != null) {
        if (reordering) reordering = false else if (selected.isNotEmpty()) selected = emptySet() else albumId = null
    }

    val introClock = remember(kind, albumId) { SystemClock.uptimeMillis() }
    var lastCount by remember { mutableStateOf(0) }
    LaunchedEffect(selected.size) { if (selected.isNotEmpty()) lastCount = selected.size }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeight = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else topInset + 92.dp

    // ---- estado do arrastar-e-soltar (todas as medidas em pixels) ----
    // Como funciona: a grade tem 3 fotos por linha, todas do mesmo tamanho. Ao arrastar, medimos quanto o dedo andou
    // (mais o que a grade rolou) e dividimos pelo tamanho de uma foto + espaçamento: isso diz em que coluna/linha
    // o dedo está, e a foto arrastada passa a ocupar essa posição na lista.
    val gridState = rememberLazyGridState()
    var dragId by remember { mutableStateOf<String?>(null) }            // foto sendo arrastada (null = nenhuma)
    var dragStartIndex by remember { mutableIntStateOf(0) }             // posição dela na lista quando o arrasto começou
    var dragDx by remember { mutableFloatStateOf(0f) }                  // quanto o dedo andou na horizontal desde o início
    var dragDy by remember { mutableFloatStateOf(0f) }                  // ...e na vertical
    var dragScroll by remember { mutableFloatStateOf(0f) }              // quanto a grade rolou sozinha durante o arrasto
    var dragStartY by remember { mutableFloatStateOf(0f) }              // altura do dedo na tela quando começou
    var tileSize by remember { mutableStateOf(IntSize.Zero) }           // tamanho medido de uma foto
    var gridTopPx by remember { mutableFloatStateOf(0f) }
    var gridBottomPx by remember { mutableFloatStateOf(0f) }
    val gapPx = with(density) { 10.dp.toPx() }                          // mesmo espaçamento da grade (Arrangement.spacedBy(10.dp))
    val allFavSelected = selected.isNotEmpty() && selected.all { wallsById[it]?.favorite == true }

    /** Descobre onde a foto arrastada deve ficar e, se mudou de lugar, atualiza a lista. */
    fun updateDragTarget() {
        val id = dragId ?: return
        val current = reorderIds.indexOf(id)
        if (current < 0 || tileSize.width == 0) return
        val stepX = tileSize.width + gapPx
        val stepY = tileSize.height + gapPx
        val col = (dragStartIndex % 3 + (dragDx / stepX).roundToInt()).coerceIn(0, 2)               // 3 colunas
        val row = (dragStartIndex / 3 + ((dragDy + dragScroll) / stepY).roundToInt()).coerceAtLeast(0)
        val target = (row * 3 + col).coerceIn(0, reorderIds.lastIndex)
        if (target != current) reorderIds = reorderIds.toMutableList().also { it.removeAt(current); it.add(target, id) }
    }

    // Rolagem automática: segurando uma foto perto da borda de cima/baixo, a grade rola sozinha.
    LaunchedEffect(dragId) {
        if (dragId == null) return@LaunchedEffect
        val edge = with(density) { 28.dp.toPx() }
        while (dragId != null) {
            val fingerY = dragStartY + dragDy                                     // onde o dedo está na tela agora
            val top = gridTopPx + headerHeightPx + edge
            val bottom = gridBottomPx - with(density) { bottomPad.toPx() } - edge
            val speed = when { fingerY < top -> -18f; fingerY > bottom -> 18f; else -> 0f }
            if (speed != 0f) { dragScroll += gridState.scrollBy(speed); updateDragTarget() }
            delay(16)
        }
    }

    GlassScope(
        Modifier.fillMaxSize(),
        chrome = {
            // ---- topo: voltar + título + ação (ou barra de seleção), tudo em vidro, sobre um degradê do fundo ----
            // Sem fundo: o cabeçalho é transparente e os botões de vidro flutuam sobre a grade, que rola por baixo deles
            // (o desfoque do vidro mostra o que passa atrás). A altura medida só serve para empurrar o 1º item para baixo.
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { headerHeightPx = it.height }) {
                Crossfade(targetState = selected.isEmpty(), animationSpec = tween(180), label = "galleryTopBar") { normal ->
                    if (normal) {
                        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", { if (album != null) albumId = null else onBack() })
                            Text(
                                if (kind == Kind.FIXED) "Galeria" else "Galeria automática", Modifier.weight(1f).padding(horizontal = 16.dp),
                                // sombra suave: o título agora fica sobre as imagens, então precisa continuar legível
                                style = MaterialTheme.typography.headlineSmall.copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 10f)), maxLines = 1
                            )
                            if (!reordering) GlassAction("Adicionar", { addFromPhone() }, icon = Icons.Rounded.Add)
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                GlassIconButton(Icons.Rounded.Close, "Cancelar seleção", { selected = emptySet() })
                                Text("${if (selected.isNotEmpty()) selected.size else lastCount} selecionada(s)", Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 10f)))
                                if (selected.size == 1) {
                                    GlassAction("Aplicar", { applyingId = selected.singleOrNull() }, icon = Icons.Rounded.Check)
                                }
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassAction("Mover", { dialog = "mover" })
                                if (selected.size == 1) GlassAction("Nomear", { text = wallsById[selected.first()]?.label.orEmpty(); dialog = "nomear" })
                                GlassAction(if (allFavSelected) "Desfavoritar" else "Favoritar", { vm.store.setFavorite(selected, !allFavSelected); selected = emptySet() })
                                GlassAction("Excluir", { toDelete = selected })
                            }
                        }
                    }
                }
            }
        }
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            state = gridState,
            userScrollEnabled = !reordering,                    // ao reordenar, o dedo é para arrastar (a grade rola pela borda)
            modifier = Modifier.fillMaxSize().onGloballyPositioned { val b = it.boundsInRoot(); gridTopPx = b.top; gridBottomPx = b.bottom },
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = headerHeight + 8.dp, bottom = bottomPad + 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ---- (automática) importar da galeria fixa + slideshow ----
            if (kind == Kind.ROTATION) item(span = { GridItemSpan(maxLineSpan) }) {
                Card(Modifier.animateItem().cascadeIn(0, introClock).fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
                    // pressScale só na linha clicável (não no cartão todo, que também tem os interruptores do slideshow)
                    Row(Modifier.fillMaxWidth().pressScale(0.98f).clickable { pick = "fixed" }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(DockIcons.Gallery, null, tint = cs.onPrimaryContainer)
                        }
                        Text("Importar da galeria fixa", Modifier.weight(1f).padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
                        Text("›", style = MaterialTheme.typography.headlineSmall, color = cs.onSurfaceVariant)
                    }
                    HorizontalDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (order.enabled) {
                            FilledTonalButton(onClick = { pick = "order" }, enabled = kindWalls.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                                Text("Escolher ordem")
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Slideshow", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("Até 2 álbuns", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        for (a in albums.filter { !it.dayNight }) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Switch(a.slide, { on -> if (!vm.store.setSlide(a.id, on)) Toast.makeText(ctx, "Máximo de 2 álbuns no slideshow.", Toast.LENGTH_SHORT).show() })
                            Text(a.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1)
                            Text("${wallsByAlbum[a.id].orEmpty().size} imagens", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        val slideAlbums = albums.filter { it.slide }
                        val slideEmpty = slideAlbums.isNotEmpty() && slideAlbums.all { wallsByAlbum[it.id].isNullOrEmpty() }
                        Text(
                            when {
                                albums.any { it.dnActive } -> "Dia e noite está ligado: a troca pelo intervalo fica pausada."
                                slideEmpty -> "Os álbuns marcados estão vazios: a troca automática não vai trocar nada."
                                slideAlbums.isNotEmpty() -> "Somente os álbuns marcados"
                                else -> "Todos os wallpapers"
                            },
                            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            if (album == null) {
                // ---- raiz: Meus álbuns ----
                if (!filtering) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Meus álbuns", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        FilledTonalButton(onClick = { text = ""; dialog = "novo" }, modifier = Modifier.pressScale()) { Icon(Icons.Rounded.Add, null, Modifier.size(20.dp)); Text("  Novo álbum") }
                    }
                }
                if (kind == Kind.ROTATION && !filtering) item(span = { GridItemSpan(maxLineSpan) }) {
                    // Álbum especial: 2 fotos (dia e noite) e a troca automática alterna só entre elas.
                    OutlinedButton(onClick = { text = "Dia e noite"; dialog = "novoDN" }, modifier = Modifier.fillMaxWidth().pressScale()) {
                        Text("Novo álbum Dia e noite (2 fotos)")
                    }
                }
                if (!filtering && albums.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Nenhum álbum ainda.", color = cs.onSurfaceVariant) }
                itemsIndexed(if (filtering) emptyList() else albums, key = { _, a -> a.id }, contentType = { _, _ -> "album" }, span = { _, _ -> GridItemSpan(3) }) { albumIndex, a ->
                    val albumWalls = wallsByAlbum[a.id].orEmpty()
                    val cover = remember(albumWalls) { albumWalls.minByOrNull { it.addedAt } }
                    val n = albumWalls.size
                    Card(Modifier.animateItem().cascadeIn(albumIndex + 1, introClock).fillMaxWidth().pressScale(0.97f).clip(DockShapes.Card).clickable { albumId = a.id }, shape = DockShapes.Card, colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
                        Column(Modifier.padding(12.dp)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant)) {
                                if (cover != null) Thumb(vm.store.thumb(cover.id), Modifier.fillMaxSize(), revision = cover.rev)
                            }
                            Text(a.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                if (a.dayNight) "Dia e noite · $n/2" + (if (a.dnActive) " · ligado" else "") else "$n imagens",
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // ---- dentro de um álbum: só o título e UM menu ⋮ (a saída é o botão voltar de vidro, no topo) ----
                item(span = { GridItemSpan(maxLineSpan) }) {
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(album.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text(
                                if (album.dayNight) "Dia e noite · $albumWallCount/2" else "$albumWallCount imagens",
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
                            )
                        }
                        Box {
                            FilledTonalIconButton(onClick = { menu = true }, modifier = Modifier.pressScale()) { Icon(Icons.Rounded.MoreVert, "Opções do álbum") }
                            DropdownMenu(
                                expanded = menu,
                                onDismissRequest = { menu = false },
                                modifier = Modifier.widthIn(min = 250.dp, max = 290.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Adicionar do celular") },
                                    leadingIcon = { Icon(PopupIcons.Phone, null, Modifier.size(18.dp)) },
                                    onClick = { menu = false; addFromPhone() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Adicionar da galeria do app") },
                                    leadingIcon = { Icon(DockIcons.Gallery, null, Modifier.size(18.dp)) },
                                    onClick = { menu = false; pick = "app" }
                                )
                                DropdownMenuItem(
                                    text = { Text("Renomear álbum") },
                                    leadingIcon = { Icon(PopupIcons.Edit, null, Modifier.size(18.dp)) },
                                    onClick = { menu = false; text = album.name; dialog = "renomear" }
                                )
                                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = cs.outlineVariant)
                                DropdownMenuItem(
                                    text = { Text("Excluir álbum", color = cs.error) },
                                    leadingIcon = { Icon(PopupIcons.Delete, null, Modifier.size(18.dp), tint = cs.error) },
                                    onClick = { menu = false; dialog = "apagarAlbum" }
                                )
                            }
                        }
                    }
                }
            }

            // ---- (álbum Dia e noite) cartão com os 2 espaços, o modo e os horários ----
            if (album != null && album.dayNight) item(key = "daynight", span = { GridItemSpan(maxLineSpan) }) {
                DayNightCard(album, wallsByAlbum[album.id].orEmpty(), vm, sharedDock, Modifier.fillMaxWidth().padding(top = 12.dp))
            }

            // ---- wallpapers: título + busca + filtros (um item só, com chave fixa para o teclado não fechar ao digitar) ----
            item(key = "wallsHeader", span = { GridItemSpan(maxLineSpan) }) {
                var sortMenu by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (album == null && filtering) "Resultados (${shown.size})" else "Wallpapers", style = MaterialTheme.typography.titleLarge)
                    if (reordering) {
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Segure uma foto e arraste para mudar a ordem. Perto da borda a lista rola sozinha.", style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { reordering = false }) { Text("Cancelar") }
                                    Button(onClick = {
                                        vm.store.reorder(reorderIds)                         // grava a ordem na biblioteca
                                        vm.prefs.setGallerySort(GallerySort.MANUAL.key)      // e passa a mostrar "Minha ordem"
                                        reordering = false
                                    }) { Text("Concluir") }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it.take(40) },
                            placeholder = { Text("Buscar pelo nome que você deu à foto") }, singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, "Limpar busca") } },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = onlyFav, onClick = { onlyFav = !onlyFav }, label = { Text("Favoritas") },
                                leadingIcon = { Icon(if (onlyFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp)) }
                            )
                            Box {
                                FilterChip(selected = false, onClick = { sortMenu = true }, label = { Text("Ordem: ${sortMode.label}") })
                                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                    for (mode in GallerySort.values()) DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        onClick = { vm.prefs.setGallerySort(mode.key); sortMenu = false }
                                    )
                                }
                            }
                            // Reordenar só faz sentido com a lista completa (sem busca/favoritas) e sem seleção em andamento.
                            if (!filtering && sorted.size > 1 && selected.isEmpty()) {
                                FilterChip(selected = false, onClick = { reorderIds = sorted.map { it.id }; reordering = true }, label = { Text("Reordenar") })
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty() && !reordering) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                val q = query.trim()
                // Cada situação tem a sua mensagem e diz o que fazer em seguida.
                when {
                    onlyFav && q.isEmpty() -> GalleryEmptyState(
                        "Nenhuma favorita ainda", "Toque no ♥ de uma foto para marcá-la. Ela aparece aqui.",
                        "Ver todas as fotos"
                    ) { onlyFav = false }
                    q.isNotEmpty() -> GalleryEmptyState(
                        "Nenhum resultado para “$q”",
                        when {
                            kindWalls.none { it.label.isNotBlank() } ->
                                "Nenhuma foto tem nome ainda. Selecione uma foto (segure nela) e toque em Nomear para poder achá-la aqui."
                            onlyFav -> "Nenhuma favorita tem esse nome. Tente outro nome ou veja todas as fotos."
                            else -> "Confira a escrita ou tente outro nome."
                        },
                        "Limpar busca"
                    ) { query = "" }
                    album != null -> GalleryEmptyState(
                        "Este álbum está vazio", "Adicione imagens do aparelho ou mova fotos da galeria para cá.",
                        "Adicionar imagens"
                    ) { addFromPhone() }
                    kindWalls.isNotEmpty() -> GalleryEmptyState(
                        "Todas as fotos estão em álbuns", "Abra um álbum para vê-las. As fotos sem álbum aparecem aqui.", null
                    ) {}
                    else -> GalleryEmptyState(
                        "Nenhuma imagem ainda", "Adicione imagens do aparelho para criar wallpapers com dock de vidro.",
                        "Adicionar imagens"
                    ) { addFromPhone() }
                }
            }
            itemsIndexed(shown, key = { _, w -> w.id }, contentType = { _, _ -> "wallpaper" }, span = { _, _ -> GridItemSpan(2) }) { index, w ->
                val on = w.id in selected
                val isDragged = reordering && dragId == w.id
                val shape = RoundedCornerShape(20.dp)
                val borderColor by animateColorAsState(if (on) cs.primary else cs.outlineVariant, tween(180), label = "tileBorderColor")
                val borderWidth by animateDpAsState(if (on) 3.dp else 1.dp, tween(180), label = "tileBorderWidth")
                var tileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                Box(
                    // A foto arrastada não anima o "deslizar para o novo lugar": ela segue o dedo (as outras deslizam normalmente).
                    Modifier.animateItem(placementSpec = if (isDragged) null else spring<IntOffset>(stiffness = Spring.StiffnessMediumLow))
                        .cascadeIn(index, introClock)
                        .onGloballyPositioned { tileCoords = it; if (tileSize != it.size) tileSize = it.size }
                        // O arrastar vem ANTES (por fora) do deslocamento visual, para o gesto não reiniciar quando a foto muda de lugar.
                        .then(
                            if (reordering) Modifier.pointerInput(w.id) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        dragId = w.id
                                        dragStartIndex = reorderIds.indexOf(w.id)
                                        dragDx = 0f; dragDy = 0f; dragScroll = 0f
                                        dragStartY = tileCoords?.localToRoot(offset)?.y ?: 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragDx += amount.x; dragDy += amount.y
                                        updateDragTarget()
                                    },
                                    onDragEnd = { dragId = null },
                                    onDragCancel = { dragId = null }
                                )
                            } else Modifier
                        )
                        .then(
                            if (isDragged) Modifier.zIndex(1f).graphicsLayer {
                                // Mesmo com a foto já no novo lugar da lista, ela continua desenhada embaixo do dedo:
                                // deslocamento do dedo, menos o quanto o lugar dela mudou, mais o quanto a grade rolou.
                                val stepX = tileSize.width + gapPx
                                val stepY = tileSize.height + gapPx
                                val shiftX = ((index % 3) - (dragStartIndex % 3)) * stepX
                                val shiftY = ((index / 3) - (dragStartIndex / 3)) * stepY
                                translationX = dragDx - shiftX
                                translationY = dragDy + dragScroll - shiftY
                                scaleX = 1.06f; scaleY = 1.06f; shadowElevation = 24f
                            } else Modifier
                        )
                        .pressScale(0.96f).aspectRatio(0.62f).clip(shape)
                        .border(borderWidth, borderColor, shape)
                        .then(
                            if (reordering) Modifier else Modifier.combinedClickable(
                                onClick = { if (selected.isNotEmpty()) selected = if (on) selected - w.id else selected + w.id else onOpen(w.id) },
                                onLongClick = { selected = if (on) selected - w.id else selected + w.id }
                            )
                        )
                ) {
                    WallpaperThumbnail(w, vm.store, sharedDock, Modifier.fillMaxSize())
                    // ♥ favorita: toque para marcar/desmarcar (no canto de cima à esquerda; o canto direito tem os selos de dock/bloqueio)
                    if (!reordering) Box(
                        Modifier.align(Alignment.TopStart).padding(6.dp).size(30.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { vm.store.setFavorite(listOf(w.id), !w.favorite) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (w.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (w.favorite) "Tirar dos favoritos" else "Marcar como favorita", Modifier.size(18.dp),
                            tint = if (w.favorite) Color(0xFFFF5A7A) else Color.White
                        )
                    }
                    // Buscando: mostra o nome da foto numa etiqueta, para dar para ver por que ela apareceu no resultado.
                    if (query.isNotBlank() && w.label.isNotBlank() && !on && !reordering) Text(
                        w.label,
                        Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    AnimatedVisibility(
                        visible = on,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                        enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                        exit = scaleOut(tween(120)) + fadeOut(tween(120))
                    ) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = cs.onPrimary)
                        }
                    }
                }
            }
        }
    }

    applyingId?.let { id ->
        GalleryApplyDialog(
            wallId = id,
            vm = vm,
            onDismiss = { applyingId = null },
            onApplied = { applyingId = null; selected = emptySet() }
        )
    }

    // ---- seletor de imagens que já estão no app ----
    if (pick == "order" && kind == Kind.ROTATION && order.enabled) {
        val candidates = remember(kindWalls, order) {
            val byDate = kindWalls.sortedBy { it.addedAt }
            order.customQueue(byDate) ?: byDate
        }
        WallPickerDialog("Ordem de troca", candidates, vm.store, sharedDock, initialOrder = order.ids,
            onConfirm = { ids -> vm.prefs.setRotationOrder(ids = ids); pick = "" },
            onDismiss = { pick = "" })
    }
    if (pick == "app") WallPickerDialog("Adicionar ao álbum", allWalls.filter { it.kind == kind && it.albumId != albumId }, vm.store, sharedDock,
        onConfirm = { ids ->
            val moved = vm.store.assignAlbum(ids, albumId)
            if (moved < ids.size) Toast.makeText(ctx, "Só cabem 2 fotos no álbum Dia e noite: $moved adicionada(s).", Toast.LENGTH_LONG).show()
            pick = ""
        }, onDismiss = { pick = "" })
    if (pick == "fixed") WallPickerDialog("Importar da galeria fixa", allWalls.filter { it.kind == Kind.FIXED }, vm.store, sharedDock,
        onConfirm = { ids -> vm.copyTo(ids, Kind.ROTATION, albumId) { n -> Toast.makeText(ctx, "$n imagem(ns) importada(s).", Toast.LENGTH_SHORT).show() }; pick = "" },
        onDismiss = { pick = "" })

    // ---- diálogos ----
    when (dialog) {
        "novo", "novoDN", "renomear", "nomear" -> AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text(when (dialog) { "novo" -> "Novo álbum"; "novoDN" -> "Novo álbum Dia e noite"; "nomear" -> "Nome da foto"; else -> "Renomear álbum" }) },
            text = {
                Column {
                    OutlinedTextField(text, { text = it.take(40) }, label = { Text("Nome") }, singleLine = true)
                    if (dialog == "nomear") Text(
                        "O nome fica escondido: aparece só quando você busca. Deixe em branco para tirar o nome.",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (dialog) {
                        "novo" -> albumId = vm.store.createAlbum(text, kind).id
                        "novoDN" -> albumId = vm.store.createDayNightAlbum(text).id
                        "nomear" -> { selected.singleOrNull()?.let { vm.store.setLabel(it, text) }; selected = emptySet() }
                        else -> album?.let { vm.store.renameAlbum(it.id, text) }
                    }
                    dialog = ""
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } }
        )
        "mover" -> AlertDialog(
            onDismissRequest = { dialog = "" }, title = { Text("Mover para o álbum") },
            text = {
                Column {
                    TextButton(onClick = { moveSelectedTo(null) }) { Text("Sem álbum") }
                    for (a in albums) TextButton(onClick = { moveSelectedTo(a.id) }) { Text(if (a.dayNight) "${a.name} (Dia e noite)" else a.name) }
                }
            },
            confirmButton = {}, dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } }
        )
        "apagarAlbum" -> AlertDialog(
            onDismissRequest = { dialog = "" }, title = { Text("Excluir o álbum?") },
            text = { Text("As imagens não são apagadas: elas só saem do álbum.") },
            confirmButton = { TextButton(onClick = { album?.let { vm.store.deleteAlbum(it.id) }; albumId = null; dialog = "" }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } }
        )
    }
    if (toDelete.isNotEmpty()) AlertDialog(
        onDismissRequest = { toDelete = emptySet() }, title = { Text("Excluir ${toDelete.size} imagem(ns)?") },
        text = { Text("Isso remove as imagens e os ajustes de dock delas do app. Não dá para desfazer.") },
        confirmButton = { TextButton(onClick = { vm.store.remove(toDelete); selected = selected - toDelete; toDelete = emptySet() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { toDelete = emptySet() }) { Text("Cancelar") } }
    )
}

/** Tela cheia para escolher várias imagens que já estão no app (Material 3). */
@Composable
private fun WallPickerDialog(
    title: String, candidates: List<Wall>, store: Store, sharedDock: SavedDock?,
    initialOrder: List<String>? = null, onConfirm: (List<String>) -> Unit, onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ordering = initialOrder != null
    var sel by remember(title) { mutableStateOf(initialOrder.orEmpty()) }
    val candidateIds = remember(candidates) { candidates.mapTo(HashSet()) { it.id } }
    val selection = remember(sel, candidateIds) { sel.filter { it in candidateIds } }
    val positions = remember(selection) { selection.withIndex().associate { (index, id) -> id to index + 1 } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(16.dp), shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerHigh) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (ordering) TextButton(onClick = { sel = emptyList() }, enabled = selection.isNotEmpty()) { Text("Limpar") }
                }
                if (ordering) Text(
                    "Toque nas fotos na ordem de troca. As demais entram depois, da mais antiga à mais recente. Os álbuns marcados no slideshow continuam valendo.",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall
                )
                if (candidates.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Nenhuma imagem disponível.", color = cs.onSurfaceVariant) }
                else LazyVerticalGrid(
                    GridCells.Adaptive(96.dp), Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(candidates, key = { it.id }) { w ->
                        val position = positions[w.id]
                        val on = position != null
                        val shape = RoundedCornerShape(16.dp)
                        val borderColor by animateColorAsState(if (on) cs.primary else cs.outlineVariant, tween(180), label = "pickBorderColor")
                        val borderWidth by animateDpAsState(if (on) 3.dp else 1.dp, tween(180), label = "pickBorderWidth")
                        Box(Modifier.pressScale(0.96f).aspectRatio(0.62f).clip(shape).border(borderWidth, borderColor, shape)
                            .clickable { sel = if (w.id in sel) sel - w.id else sel + w.id }
                            .semantics { if (ordering) stateDescription = if (position != null) "Posição $position" else "Sem posição definida" }) {
                            WallpaperThumbnail(w, store, sharedDock, Modifier.fillMaxSize())
                            androidx.compose.animation.AnimatedVisibility(
                                visible = on,
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                                enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                                exit = scaleOut(tween(120)) + fadeOut(tween(120))
                            ) {
                                Box(Modifier.height(26.dp).widthIn(min = 26.dp).clip(CircleShape).background(cs.primary).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                    if (ordering) Text(position?.toString().orEmpty(), style = MaterialTheme.typography.labelMedium, color = cs.onPrimary)
                                    else Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = cs.onPrimary)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Button(onClick = { onConfirm(selection) }, enabled = ordering || selection.isNotEmpty(), modifier = Modifier.pressScale()) {
                        Text(if (ordering) "Salvar ordem" else "Adicionar (${selection.size})")
                    }
                }
            }
        }
    }
}
