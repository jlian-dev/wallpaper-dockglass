package com.dockliquida.app.ui

import android.widget.Toast
import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dockliquida.app.data.OutMode
import com.dockliquida.app.glass.BevelProfile
import com.dockliquida.app.glass.GlassStyle
import com.dockliquida.app.system.DockOverlay
import com.dockliquida.app.system.WallTarget
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically


/*
 * EditorScreen.kt — editor no layout da versão anterior: botões de vidro no topo (voltar / ampliar), prévia no meio
 * e painel Material 3 embaixo (abas Base | Dock + menu ⋮). O painel NUNCA cobre a imagem.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: EditorVM, wallId: String, onClose: () -> Unit, onSwitchWall: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var showSwitch by remember { mutableStateOf(false) }     // diálogo "Trocar de wallpaper"
    val libraryWalls by vm.store.walls.collectAsState()
    var big by remember { mutableStateOf(false) }          // prévia ampliada (esconde o painel)
    var tab by remember { mutableStateOf("base") }         // base | dock
    var menu by remember { mutableStateOf(false) }
    var askTarget by remember { mutableStateOf(false) }    // painel inferior "Aplicar em…"
    var targetSelected by remember { mutableStateOf(WallTarget.values().first()) }
    val cs = MaterialTheme.colorScheme
    // Seletor do Android para escolher a nova foto (não precisa de permissão de armazenamento)
    val swapPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.replaceImage(uri) }
    // Android Storage Access Framework: usuário escolhe onde guardar/abrir a Dock.
    val exportDock = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportDock(uri)
    }
    val importDock = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importDock(uri)
    }

    LaunchedEffect(wallId) { vm.open(wallId) }
    BackHandler { onClose() }                       // onClose anima a saída e só então fecha o editor (vm.close)

    // Resultado do alinhamento sobre a tela inicial (sobreposição)
    val overlayResult by DockOverlay.result.collectAsState()
    LaunchedEffect(overlayResult) { overlayResult?.let { vm.applyOverlay(it) } }
    LaunchedEffect(vm.message) { vm.message?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.message = null } }

    // Escolher OUTRO wallpaper que já está no app, sem sair do editor. Só aparecem as fotos da mesma galeria da atual.
    if (showSwitch) {
        val current = vm.wall
        WallSwitchDialog(
            walls = libraryWalls.filter { current != null && it.kind == current.kind },
            currentId = current?.id, store = vm.store, sharedDock = vm.prefs.currentSharedDock(),
            onPick = { id -> showSwitch = false; onSwitchWall(id) },   // o AppRoot muda o id aberto; vm.open() salva a foto anterior
            onDismiss = { showSwitch = false }
        )
    }

    Box(Modifier.fillMaxSize()) {
        GlassScope(
            Modifier.fillMaxSize(),
            chrome = {
                // ---- topo: voltar e ampliar em vidro (desfocam a prévia quando ela passa por baixo) ----
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", { onClose() })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassIconButton(DockIcons.Gallery, "Trocar de wallpaper", { showSwitch = true })
                        GlassIconButton(if (big) DockIcons.FullscreenExit else DockIcons.Fullscreen, if (big) "Mostrar painel" else "Ampliar prévia", { big = !big })
                    }
                }
            }
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 4.dp)) {
                EditorPreviews(vm, Modifier.weight(1.8f))

                if (!big) {
                    // ---- painel Material 3: superfície em camada, cantos de 28 dp no topo ----
                    Surface(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = cs.surfaceContainer, tonalElevation = 2.dp) {
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                EditorSlidingTabs(tab, onSelect = { tab = it }, modifier = Modifier.weight(1f))
                                Box(Modifier.padding(start = 10.dp)) {
                                    FilledTonalIconButton(onClick = { menu = true }, Modifier.size(52.dp).pressScale()) { Icon(Icons.Rounded.MoreVert, "Mais opções") }
                                    DropdownMenu(
                                        expanded = menu,
                                        onDismissRequest = { menu = false },
                                        modifier = Modifier.widthIn(min = 250.dp, max = 290.dp)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Aplicar como wallpaper") },
                                            leadingIcon = { Icon(PopupIcons.Phone, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; askTarget = true }
                                        )
                                        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = cs.outlineVariant)
                                        DropdownMenuItem(
                                            text = { Text("Baixar em alta resolução") },
                                            leadingIcon = { Icon(PopupIcons.Download, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; vm.exportPng(true) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Baixar PNG") },
                                            leadingIcon = { Icon(DockIcons.Gallery, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; vm.exportPng(false) }
                                        )
                                        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = cs.outlineVariant)
                                        DropdownMenuItem(
                                            text = { Text("Salvar só a Dock") },
                                            leadingIcon = { Icon(PopupIcons.Save, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; exportDock.launch("DockLiquida_Dock.json") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Importar Dock") },
                                            enabled = vm.dockEnabled,
                                            leadingIcon = { Icon(PopupIcons.Folder, null, Modifier.size(18.dp)) },
                                            onClick = { menu = false; importDock.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                                        )
                                    }
                                }
                            }
                            val baseScroll = rememberScrollState()
                            val dockScroll = rememberScrollState()
                            Column(Modifier.weight(1f).verticalScroll(if (tab == "dock") dockScroll else baseScroll)
                                .padding(horizontal = 16.dp, vertical = 6.dp).navigationBarsPadding()) {
                                // Troca de painel: o novo desliza para dentro e o antigo para fora, na direção da aba (e a altura se ajusta).
                                AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = {
                                        val toDock = targetState == "dock"
                                        (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { w -> if (toDock) w / 6 else -w / 6 } + fadeIn(tween(220, delayMillis = 60)))
                                            .togetherWith(slideOutHorizontally(tween(160)) { w -> if (toDock) -w / 6 else w / 6 } + fadeOut(tween(120)))
                                    },
                                    label = "editorPanel"
                                ) { current ->
                                    // Column: os painéis emitem vários blocos soltos; aqui eles precisam ficar empilhados.
                                    Column {
                                        if (current == "base") {
                                            BasePanel(vm, onSwapPhoto = {
                                                swapPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            })
                                            LockScreenPanel(vm)
                                        } else DockPanel(vm)
                                    }
                                }
                            }
                        }
                    }
                } else Box(Modifier.navigationBarsPadding())
            }
        }

        // ---- "carregando" por cima de tudo (bloqueia toques) ----
        val busyText = vm.busy
        var lastBusy by remember { mutableStateOf("") }              // guarda o texto para ele não sumir antes do fade de saída
        LaunchedEffect(busyText) { if (busyText != null) lastBusy = busyText }
        AnimatedVisibility(visible = busyText != null, enter = fadeIn(tween(150)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Color.White)
                    Text(busyText ?: lastBusy, color = Color.White)
                }
            }
        }
    }

    if (askTarget) {
        ModalBottomSheet(
            onDismissRequest = { askTarget = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = cs.surfaceContainerHigh
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("Aplicar wallpaper em", style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 6.dp))
                AnimatedVisibility(
                    visible = com.dockliquida.app.BuildConfig.DEBUG || vm.lockEnabled,
                    enter = fadeIn(tween(200)) + expandVertically(tween(240, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing))
                ) {
                    val home = if (vm.dockEnabled) "Inicial com Dock" else "Inicial sem Dock"
                    Text("$home · Bloqueio sem Dock", style = MaterialTheme.typography.bodyMedium)
                }
                WallTarget.values().forEach { target ->
                    val active = targetSelected == target
                    // Cores mudam suavemente ao escolher outra opção (as cores finais são as mesmas de antes).
                    val rowColor by animateColorAsState(if (active) cs.primaryContainer else cs.surfaceContainer, tween(220), label = "targetBg")
                    val iconColor by animateColorAsState(if (active) cs.onPrimaryContainer else cs.onSurfaceVariant, tween(220), label = "targetIcon")
                    val labelColor by animateColorAsState(if (active) cs.onPrimaryContainer else cs.onSurface, tween(220), label = "targetText")
                    Surface(
                        onClick = { targetSelected = target },
                        shape = RoundedCornerShape(18.dp),
                        color = rowColor,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 58.dp).pressScale(0.98f)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                 when (target) {
                                     WallTarget.HOME -> PopupIcons.Phone
                                     WallTarget.LOCK -> PopupIcons.Lock
                                     WallTarget.BOTH -> DockIcons.Gallery
                                 },
                                 null, Modifier.size(18.dp),
                                 tint = iconColor
                             )
                            Text(target.label, Modifier.weight(1f),
                                color = labelColor)
                            AnimatedVisibility(
                                visible = active,
                                enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                                exit = scaleOut(tween(120)) + fadeOut(tween(120))
                            ) {
                                Icon(PopupIcons.Check, "Selecionado", Modifier.size(18.dp), tint = cs.onPrimaryContainer)
                            }
                        }
                    }
                }
                Button(
                    onClick = { val chosen = targetSelected; askTarget = false; vm.applyWallpaper(chosen) },
                    modifier = Modifier.fillMaxWidth().height(52.dp).pressScale(),
                    shape = RoundedCornerShape(32.dp)
                ) { Text("Aplicar") }
                TextButton(
                    onClick = { askTarget = false },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancelar") }
            }
        }
    }
}

/** As duas imagens dividem a mesma área; nenhuma fica sobre a outra. */
@Composable
private fun EditorPreviews(vm: EditorVM, modifier: Modifier) {
    val split = vm.lockEnabled && vm.lockPreviewVisible
    Column(modifier.fillMaxWidth().padding(top = 62.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxSize()) {
                // O painel do bloqueio entra deslizando da esquerda com fade e sai do mesmo jeito. (A prévia principal
                // muda de largura de uma vez só: animar o tamanho dela refaria a imagem a cada quadro.)
                AnimatedVisibility(
                    visible = split,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    enter = fadeIn(tween(260)) + slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 5 },
                    exit = fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -it / 5 }
                ) { LockScreenPreviewPane(vm, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (split) Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                        Text("Inicial", Modifier.cascadeIn(0), style = MaterialTheme.typography.labelLarge)
                    }
                    PreviewArea(vm, Modifier.weight(1f))
                }
            }
            // O botão para reabrir a prévia do bloqueio surge/some com escala (mola) + fade.
            // Nome completo de propósito: aqui estamos num Box DENTRO de uma Column, e o Kotlin escolheria a versão
            // ColumnScope.AnimatedVisibility (da Column de fora), que o Compose proíbe. Assim usa a função "solta".
            androidx.compose.animation.AnimatedVisibility(
                visible = vm.lockEnabled && !vm.lockPreviewVisible,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
                enter = fadeIn(tween(200)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(tween(120)) + scaleOut(tween(120))
            ) { LockScreenPreviewRestore(vm) }
        }
        // Legenda como na versão anterior: tamanho, % da prévia e aviso se a foto estiver muito ampliada
        val up = vm.upscale()
        val pct = (vm.shownFactor * 100).roundToInt()
        Text(
            "${vm.outW} × ${vm.outH} px (prévia a $pct%, o PNG sai em 100%)" +
                if (up > 1.05) " · papel de parede ampliado ${"%.2f".format(up)}×: pode perder nitidez" else "",
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Prévia com gestos (composable próprio: a troca do bitmap a cada quadro NÃO recompõe os sliders).
 * A imagem tem o tamanho EXATO da geometria, então o toque corresponde ao pixel certo da saída.
 */
@Composable
private fun PreviewArea(vm: EditorVM, modifier: Modifier) {
    // Primeira vez que a prévia fica pronta: aparece com fade e crescendo de 96% a 100% (as próximas só atualizam a imagem).
    val appear = remember { Animatable(0f) }
    val hasPreview = vm.preview != null
    LaunchedEffect(hasPreview) { if (hasPreview && appear.value < 1f) appear.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
            Box(
                Modifier.fillMaxSize()
                    .onSizeChanged { vm.setBox(it.width.toFloat(), it.height.toFloat()) }
                    .pointerInput(vm, vm.dockEnabled) {
                        // Arrastar a dock move a dock; arrastar o resto move o papel de parede; pinça dá zoom.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            vm.beginGesture()
                            val g = vm.geometry()
                            val onDock = vm.hitDock((down.position.x - g.ox) / g.scale, (down.position.y - g.oy) / g.scale)
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (pressed >= 2 && zoom != 1f) vm.zoomBy(zoom)
                                if (pan != Offset.Zero) {
                                    if (onDock && pressed < 2) vm.dragDock(pan.x / g.scale, pan.y / g.scale)
                                    else vm.panWallpaper(pan.x / g.scale, pan.y / g.scale)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = vm.preview
                val previewError = vm.previewError
                if (previewError != null) {
                    Text(previewError, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                } else if (bmp != null) {
                    val g = vm.geometry()
                    val d = LocalDensity.current
                    val shape = RoundedCornerShape(24.dp)
                    Image(
                        bmp.asImageBitmap(), "Prévia",
                        Modifier.size(with(d) { (vm.outW * g.scale).toDp() }, with(d) { (vm.outH * g.scale).toDp() })
                            .graphicsLayer { alpha = appear.value; val sc = 0.96f + 0.04f * appear.value; scaleX = sc; scaleY = sc }
                            .clip(shape),
                        contentScale = ContentScale.FillBounds
                    )
                } else CircularProgressIndicator()
            }
        }

    }
}

// ============================================================================================ aba BASE

/** Uma unica pill desliza entre Base e Dock, sem alterar os outros seletores. */
@Composable
private fun EditorSlidingTabs(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerHighest
    ) {
        // Box comum: nao precisamos mais medir a largura em dp, entao BoxWithConstraints saiu.
        Box(Modifier.padding(4.dp)) {

            // bias = posicao horizontal da pill: -1f = encostada na esquerda (Base), 1f = na direita (Dock).
            val pillBias by animateFloatAsState(
                targetValue = if (selected == "base") -1f else 1f, // valor final da animacao
                animationSpec = tween(
                    durationMillis = 280,                // duracao do deslize
                    easing = FastOutSlowInEasing         // comeca rapido e termina suave
                ),
                label = "editorTabSlide"
            )

            // Fundo da selecao: existe uma unica pill que muda de posicao.
            // matchParentSize() = ocupa exatamente o tamanho da Row de abas (sem influenciar nele).
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .fillMaxWidth(0.5f)   // a pill ocupa metade da largura (uma aba)
                        .fillMaxHeight()      // e toda a altura
                        // BiasAlignment posiciona a pill: -1 esquerda, 0 centro, 1 direita.
                        // Como a pill tem metade da largura, ela vai de uma aba ate a outra.
                        .align(BiasAlignment(horizontalBias = pillBias, verticalBias = 0f))
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.primaryContainer)
                )
            }

            Row(Modifier.fillMaxWidth()) {
                for ((key, title) in listOf("base" to "Base", "dock" to "Dock")) {
                    val active = selected == key

                    // Guarda o "estado de interação" (pressionado, foco...) desta aba.
                    // Só precisamos dele para dizer ao clickable que NÃO queremos o efeito de ripple.
                    val interaction = remember { MutableInteractionSource() }

                    val textColor by animateColorAsState(
                        targetValue = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        animationSpec = tween(durationMillis = 220),
                        label = "editorTabText"
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            // indication = null desliga o ripple/destaque cinza padrão do clique.
                            // Ele era o "fantasma" claro que aparecia por cima da pill durante a troca.
                            // Quem dá o feedback visual agora é só a pill deslizando.
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) { onSelect(key) }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            color = textColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BasePanel(vm: EditorVM, onSwapPhoto: () -> Unit) {
    val p = vm.params
    // Reutiliza o vidro da interface: mais fino e com a mesma refração/contorno dos outros botões.

    Button(
        onClick = onSwapPhoto,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .pressScale(),
        shape = RoundedCornerShape(24.dp)
    ) {
        Icon(
            imageVector = DockIcons.Gallery,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = "Trocar imagem",
            style = MaterialTheme.typography.labelLarge
        )
    }

    SectionCard("Tamanho do papel de parede") {
        ChipRow(OutMode.values().map { it.name to it.label }, vm.outMode.name) { vm.setOutMode(OutMode.valueOf(it)) }
        if (vm.outMode == OutMode.CUSTOM) {
            // Largura e altura (só no modo Personalizado): aplica apenas números válidos
            var wTxt by remember(vm.outW) { mutableStateOf(vm.outW.toString()) }
            var hTxt by remember(vm.outH) { mutableStateOf(vm.outH.toString()) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(wTxt, { wTxt = it.filter(Char::isDigit).take(4); wTxt.toIntOrNull()?.let { w -> if (w >= 64) vm.setOutMode(OutMode.CUSTOM, w, vm.outH) } },
                    label = { Text("Largura") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(hTxt, { hTxt = it.filter(Char::isDigit).take(4); hTxt.toIntOrNull()?.let { h -> if (h >= 64) vm.setOutMode(OutMode.CUSTOM, vm.outW, h) } },
                    label = { Text("Altura") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        } else {
            Text("${vm.outW} × ${vm.outH} px", style = MaterialTheme.typography.bodyMedium)
        }
    }
    SectionCard("Enquadramento e desfoque") {
        LabeledSlider("Desfoque do papel de parede", p.wpBlur.toFloat(), 0f..60f, "${p.wpBlur}") { v -> vm.update { it.copy(wpBlur = v.roundToInt()) } }
        LabeledSlider("Zoom (corta mais)", p.zoom.toFloat(), 100f..400f, "${p.zoom}%") { v -> vm.update { it.copy(zoom = v.roundToInt()) } }
        LabeledSlider("Mover na horizontal", p.panX.toFloat(), -100f..100f, "${p.panX}") { v -> vm.update { it.copy(panX = v.roundToInt()) } }
        LabeledSlider("Mover na vertical", p.panY.toFloat(), -100f..100f, "${p.panY}") { v -> vm.update { it.copy(panY = v.roundToInt()) } }
        FilledTonalButton(onClick = { vm.resetFraming() }, modifier = Modifier.fillMaxWidth().pressScale()) { Text("Restaurar enquadramento") }
    }
}

// ============================================================================================ aba DOCK
@Composable
private fun DockPanel(vm: EditorVM) {
    val enabled = vm.dockEnabled
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = enabled, role = Role.Switch, onValueChange = vm::changeDockEnabled)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Usar Dock neste wallpaper", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = enabled, onCheckedChange = null)
        }
    }
    if (!enabled) return

    val p = vm.params
    SectionCard("Posição da dock (precisão de 1 px)") {
        Button(
            onClick = { vm.startOverlay() }, Modifier.fillMaxWidth().height(56.dp).pressScale(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        ) { Text("Alinhar sobre a tela inicial", style = MaterialTheme.typography.titleSmall) }
        Stepper("Posição Y", p.y) { v -> vm.update { it.copy(y = v) } }
        Stepper("Posição X", p.x) { v -> vm.update { it.copy(x = v) } }
        Stepper("Largura", p.w) { v -> vm.update { it.copy(w = v.coerceAtLeast(20)) } }
        Stepper("Altura", p.h) { v -> vm.update { it.copy(h = v.coerceAtLeast(20)) } }
        Stepper("Curvatura", p.r) { v -> vm.update { it.copy(r = v.coerceAtLeast(0)) } }
    }
    SectionCard("Efeito de vidro") {
        ChipRow(GlassStyle.values().map { it.name to it.label }, vm.style?.name) { vm.applyStyle(GlassStyle.valueOf(it)) }
        Text("Formato do bisel", style = MaterialTheme.typography.labelMedium)
        ChipRow(BevelProfile.values().map { it.name to it.label }, p.profile.name) { k -> vm.update { it.copy(profile = BevelProfile.valueOf(k)) } }
        LabeledSlider("Desfoque do vidro", p.blur.toFloat(), 0f..60f, "${p.blur}") { v -> vm.update { it.copy(blur = v.roundToInt()) } }
        LabeledSlider("Largura do bisel", p.bevel.toFloat(), 8f..150f, "${p.bevel}") { v -> vm.update { it.copy(bevel = v.roundToInt()) } }
        LabeledSlider("Espessura do vidro", p.thick.toFloat(), 4f..200f, "${p.thick}") { v -> vm.update { it.copy(thick = v.roundToInt()) } }
        LabeledSlider("Índice de refração", p.ior, 1f..2f, "%.2f".format(p.ior)) { v -> vm.update { it.copy(ior = (v * 100).roundToInt() / 100f) } }
        LabeledSlider("Escala da refração", p.scale.toFloat(), 0f..150f, "${p.scale}%") { v -> vm.update { it.copy(scale = v.roundToInt()) } }
        LabeledSlider("Aberração cromática", p.chroma.toFloat(), 0f..30f, "${p.chroma}%") { v -> vm.update { it.copy(chroma = v.roundToInt()) } }
        LabeledSlider("Brilho especular", p.shine.toFloat(), 0f..100f, "${p.shine}") { v -> vm.update { it.copy(shine = v.roundToInt()) } }
        LabeledSlider("Ângulo da luz", p.angle.toFloat(), -180f..180f, "${p.angle}°") { v -> vm.update { it.copy(angle = v.roundToInt()) } }
        FilledTonalButton(onClick = { vm.resetDock() }, modifier = Modifier.fillMaxWidth().pressScale()) { Text("Repor valores padrão") }
    }
}

/** Ajuste fino como na versão anterior: [−1] [valor] [+1] com botões e campo de contorno (Material 3). */
@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        StepBtn("−1") { onChange(value - 1) }
        var editing by remember { mutableStateOf(false) }
        var typed by remember { mutableStateOf("") }
        Box(
            Modifier.padding(horizontal = 6.dp).width(88.dp).height(48.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .clickable { typed = value.toString(); editing = true },
            contentAlignment = Alignment.Center
        ) { Text("$value", style = MaterialTheme.typography.bodyLarge) }
        if (editing) {
            AlertDialog(
                onDismissRequest = { editing = false },
                title = { Text(label) },
                text = {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { input ->
                            if (input.length <= 10 && input.all { it.isDigit() || it == '-' } && input.count { it == '-' } <= 1 && (input.indexOf('-') <= 0)) typed = input
                        },
                        label = { Text("Valor em pixels") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val newValue = typed.toIntOrNull()
                        if (newValue != null) { onChange(newValue); editing = false }
                    }, enabled = typed.toIntOrNull() != null) { Text("Confirmar") }
                },
                dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancelar") } }
            )
        }
        StepBtn("+1") { onChange(value + 1) }
    }
}

@Composable
private fun StepBtn(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, Modifier.size(width = 56.dp, height = 48.dp).pressScale(0.92f), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(0.dp)) {
        Text(text, fontSize = 15.sp, maxLines = 1)
    }
}
