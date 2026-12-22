package com.dockliquida.app.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dockliquida.app.data.Kind
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/**
 * Raiz do app: tema Material 3 + abas + editor em tela cheia.
 * O Liquid Glass aparece em dois lugares: a barra inferior (aqui) e os botões do topo (nas telas).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRoot() {
    val app: AppVM = viewModel()
    val theme by app.prefs.theme.collectAsState()
    val glassFull by app.prefs.glassFull.collectAsState()
    val dynamicColors by app.prefs.dynamicColors.collectAsState()
    val amoled by app.prefs.amoled.collectAsState()
    // Historico real de abas: voltar remove a ultima, sem alternar em circulo.
    var tabHistory by rememberSaveable { mutableStateOf(listOf("home")) }
    val tab = tabHistory.last()
    // Álbum aberto em cada galeria (null = raiz, a lista de álbuns).
    // Fica guardado AQUI, e não dentro da GalleryScreen, porque a GalleryScreen sai da tela quando o editor abre
    // e tudo o que ela guarda sozinha se perde. Como o AppRoot continua vivo, estes valores sobrevivem.
    var fixedAlbumId by rememberSaveable { mutableStateOf<String?>(null) }
    var rotationAlbumId by rememberSaveable { mutableStateOf<String?>(null) }
    fun openTab(destination: String) {
        if (tab != destination) {
            tabHistory = tabHistory + destination
            // Trocar de aba pelo menu começa sempre na raiz da galeria, como era antes.
            fixedAlbumId = null
            rotationAlbumId = null
        }
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    /**
     * Chamada quando o editor termina de fechar. Decide para onde o usuário volta:
     *  • a foto estava em um álbum  -> abre a aba certa (Galeria ou Auto) já dentro desse álbum;
     *  • a foto NÃO estava em álbum -> não mexe em nada: o app volta para a última tela em que estava.
     */
    fun returnFromEditor(wallId: String) {
        val wall = app.store.wall(wallId) ?: return                  // foto apagada enquanto editava: nada a fazer
        val albumOfWall = wall.albumId ?: return                     // sem álbum: fica na tela anterior
        // Só vale se o álbum ainda existe (pode ter sido apagado) e é do mesmo tipo da foto.
        if (app.store.albums.value.none { it.id == albumOfWall && it.kind == wall.kind }) return
        val destination = if (wall.kind == Kind.FIXED) "gallery" else "auto"
        if (tab != destination) tabHistory = tabHistory + destination  // entra no histórico: "voltar" desfaz certinho
        if (wall.kind == Kind.FIXED) fixedAlbumId = albumOfWall else rotationAlbumId = albumOfWall
    }
    val context = LocalContext.current
    var lastExitBack by remember { mutableLongStateOf(0L) }

    // ---- barra inferior que some ao rolar para baixo e volta ao rolar para cima ----
    var navVisible by remember { mutableStateOf(true) }
    val imeVisible = WindowInsets.isImeVisible                         // teclado aberto = usuário digitando
    val imeNow by rememberUpdatedState(imeVisible)
    val uiDensity = LocalDensity.current
    // Só passa a valer depois de ~28 dp de rolagem na mesma direção (evita tremidinhas disparando a animação).
    val navScroll = remember { NavBarScrollConnection(with(uiDensity) { 28.dp.toPx() }, { imeNow }) { navVisible = it } }
    // Trocou de aba, abriu/fechou o editor ou entrou/saiu de um álbum: a barra volta a aparecer.
    LaunchedEffect(tab, editing, fixedAlbumId, rotationAlbumId) { navVisible = true }

    DockTheme(theme, dynamicColors = dynamicColors, amoled = amoled) {
        CompositionLocalProvider(LocalGlassFull provides glassFull) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                AppLaunchScreen {
                    val id = editing
                    if (id != null) {
                        val editor: EditorVM = viewModel()
                        EditorTransition(onClosed = { editor.close(); editing = null; returnFromEditor(id) }) { requestClose ->
                            // onSwitchWall: trocar de wallpaper dentro do editor. Mudar `editing` faz o editor abrir o outro,
                            // e ao sair voltamos para o álbum DESTE último wallpaper (returnFromEditor usa o id atual).
                            EditorScreen(editor, id, requestClose, onSwitchWall = { editing = it })
                        }
                    } else {
                        // Gestos do album e da selecao sao tratados dentro de GalleryScreen.
                        // Na raiz, um gesto volta a aba anterior; dois gestos proximos saem do app.
                        BackHandler {
                            if (tabHistory.size > 1) {
                                tabHistory = tabHistory.dropLast(1)
                                fixedAlbumId = null                    // mudou de aba pelo gesto: começa na raiz
                                rotationAlbumId = null
                                lastExitBack = 0L
                            } else {
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastExitBack <= 2000L) {
                                    (context as? android.app.Activity)?.finish()
                                } else {
                                    lastExitBack = now
                                    Toast.makeText(context, "Deslize novamente para sair", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        // Espaço no fim das listas para a barra inferior não cobrir o último item: altura da barra + folga + a área
                        // do sistema (barra de gestos ou 3 botões, que varia de aparelho para aparelho).
                        // Com a barra escondida, o espaço encolhe suavemente (só afeta o FIM da lista): nada de faixa vazia.
                        val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val navSpace by animateDpAsState(
                            if (navVisible) 56.dp + systemBottom else systemBottom + 12.dp,
                            tween(300, easing = FastOutSlowInEasing), label = "navSpace"
                        )
                        val goHome = { openTab("home") }
                        GlassScope(
                            Modifier.fillMaxSize(),
                            chrome = {
                                // Barra inferior de vidro: o conteúdo (grade de imagens) rola por baixo e fica desfocado.
                                // AnimatedVisibility: ao sumir, desliza para a borda de baixo enquanto some (fade); ao voltar,
                                // faz o caminho inverso. O espaço que ela ocupa nunca é "devolvido" ao conteúdo (a barra flutua
                                // por cima), então nada pula de lugar.
                                AnimatedVisibility(
                                    visible = navVisible,
                                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
                                    enter = slideInVertically(tween(450, easing = FastOutSlowInEasing)) { it * 2 } + fadeIn(tween(330)),
                                    exit = slideOutVertically(tween(360, easing = FastOutLinearInEasing)) { it * 2 } + fadeOut(tween(270))
                                ) {
                                    GlassSurface(Modifier, CircleShape, elevation = 8.dp) {
                                        // Barra fina: ~46 dp de altura, ocupa só o necessário e fica centralizada
                                        Row(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                            NavItem(tab == "home", Icons.Rounded.Home, "Início") { openTab("home") }
                                            NavItem(tab == "gallery", DockIcons.Gallery, "Galeria") { openTab("gallery") }
                                            NavItem(tab == "auto", Icons.Rounded.Refresh, "Auto") { openTab("auto") }
                                            NavItem(tab == "settings", Icons.Rounded.Settings, "Ajustes") { openTab("settings") }
                                        }
                                    }
                                }
                            }
                        ) {
                            // Saída e entrada sequenciais: a tela anterior some antes de montar a próxima.
                            // Isso evita renderizar duas galerias pesadas simultaneamente.
                            var visibleTab by rememberSaveable { mutableStateOf(tab) }
                            val screenOpacity = remember { Animatable(1f) }
                            val screenOffset = remember { Animatable(0f) }

                            val tabOrder = listOf("home", "gallery", "auto", "settings")
                            LaunchedEffect(tab) {
                                if (visibleTab != tab) {
                                    // +1: a aba nova fica à direita da atual (a tela entra pela direita); -1: entra pela esquerda.
                                    val dir = if (tabOrder.indexOf(tab) >= tabOrder.indexOf(visibleTab)) 1f else -1f
                                    coroutineScope {                                      // saída: some e escorrega um pouco para o lado oposto
                                        launch { screenOpacity.animateTo(0f, animationSpec = tween(95)) }
                                        launch { screenOffset.animateTo(-16f * dir, animationSpec = tween(95, easing = FastOutLinearInEasing)) }
                                    }
                                    visibleTab = tab
                                    screenOffset.snapTo(24f * dir)
                                    coroutineScope {                                      // entrada: aparece e assenta no lugar com mola
                                        launch { screenOpacity.animateTo(1f, animationSpec = tween(220)) }
                                        launch { screenOffset.animateTo(0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) }
                                    }
                                } else if (screenOpacity.value != 1f || screenOffset.value != 0f) {
                                    coroutineScope {
                                        launch { screenOpacity.animateTo(1f, tween(220)) }
                                        launch { screenOffset.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) }
                                    }
                                }
                            }
                            Box(
                                Modifier.fillMaxSize().graphicsLayer {
                                    alpha = screenOpacity.value
                                    translationX = screenOffset.value * density
                                }.nestedScroll(navScroll)          // ouve a rolagem de qualquer tela (lista, grade, coluna) sem interferir
                            ) {
                                when (visibleTab) {
                                    "home" -> HomeScreen(app, { editing = it }, navSpace)
                                    "gallery" -> GalleryScreen(Kind.FIXED, app, { editing = it }, goHome, navSpace, fixedAlbumId) { fixedAlbumId = it }
                                    "auto" -> GalleryScreen(Kind.ROTATION, app, { editing = it }, goHome, navSpace, rotationAlbumId) { rotationAlbumId = it }
                                    else -> SettingsScreen(app, navSpace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
