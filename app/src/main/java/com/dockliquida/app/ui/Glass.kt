package com.dockliquida.app.ui

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer

/*
 * Glass.kt — o Liquid Glass da INTERFACE (usado só na barra inferior e nos botões do topo).
 * --------------------------------------------------------------------------
 * Como funciona o desfoque de verdade (Android 12+):
 *   1) A tela inteira (a "fonte") é gravada numa camada gráfica (GraphicsLayer) além de ser desenhada normalmente.
 *   2) Cada peça de vidro desenha uma CÓPIA dessa camada, deslocada para a posição dela, com desfoque (BlurEffect),
 *      e por cima coloca uma película clara e uma borda de luz.
 *   Resultado: o que passa por baixo da barra (a grade de imagens rolando) fica realmente borrado.
 * No Android 8–11 não há RenderEffect: o vidro vira uma superfície translúcida simples (sem desfoque).
 *
 * IMPORTANTE: as peças de vidro ficam FORA da "fonte" (irmãs dela), senão uma desenharia a si mesma.
 */

/** A camada gravada + onde (em pixels da janela) começa o conteúdo gravado. */
class Backdrop(val layer: GraphicsLayer) { var origin by mutableStateOf(Offset.Zero) }

/** A fonte de desfoque "ativa" para as peças de vidro desenhadas dentro deste escopo. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Preferência da interface: vidro atual ligado; superfícies Material 3 desligado. */
val LocalGlassFull = staticCompositionLocalOf { false }

/**
 * Cria uma fonte de desfoque. `content` é o conteúdo da tela (rolável, imagens…); `chrome` são as peças de vidro
 * (botões do topo, barra inferior) que ficam POR CIMA e desfocam o que está embaixo.
 */
@Composable
fun GlassScope(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.background,
    chrome: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    // Sem Liquid Glass, não precisamos capturar nem desfocar o fundo da tela.
    if (!LocalGlassFull.current) {
        Box(modifier) {
            Box(Modifier.fillMaxSize().background(background), content = content)
            chrome()
        }
        return
    }

    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { Backdrop(layer) }
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Box(modifier) {
            Box(
                Modifier.fillMaxSize()
                    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }   // para alinhar a cópia desfocada
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }            // grava o conteúdo na camada…
                        drawLayer(layer)                                              // …e desenha normalmente na tela
                    }
                    .background(background),                                          // o fundo entra na gravação (fica depois do drawWithContent)
                content = content
            )
            chrome()
        }
    }
}

/** O tema atual é escuro? */
@Composable
fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Refração de verdade para o vidro da interface (Android 13+, API 33).
 * --------------------------------------------------------------------------
 * O desfoque sozinho parece "plástico fosco". O que dá a cara de Liquid Glass é a BORDA entortar a luz:
 * perto da borda, cada pixel mostra o que há um pouco mais para DENTRO do vidro, como numa lente grossa.
 * Isso é feito por um pequeno programa de GPU (AGSL) que roda sobre a cópia desfocada do fundo.
 * É a mesma ideia do motor das docks (GlassEngine), só que em tempo real e só na interface.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class GlassRefraction {
    private val shader = RuntimeShader(AGSL)
    private var lastKey = FloatArray(0)                                   // últimos valores usados (para não recriar o efeito à toa)
    private var cached: androidx.compose.ui.graphics.RenderEffect? = null

    /** Devolve o efeito "desfoca e depois refrata". Só recria quando algum número muda (tamanho, raio…). */
    fun effect(w: Float, h: Float, radius: Float, bevel: Float, strength: Float, chroma: Float, blur: Float): androidx.compose.ui.graphics.RenderEffect {
        val key = floatArrayOf(w, h, radius, bevel, strength, chroma, blur)
        cached?.let { if (key.contentEquals(lastKey)) return it }
        shader.setFloatUniform("size", w, h)               // tamanho da peça de vidro, em px
        shader.setFloatUniform("radius", radius)           // raio do canto, em px
        shader.setFloatUniform("bevel", bevel)             // largura da faixa de borda que entorta a luz, em px
        shader.setFloatUniform("strength", strength)       // quanto a luz desvia na borda, em px
        shader.setFloatUniform("chroma", chroma)           // aberração cromática (0 = nenhuma)
        val blurEffect = android.graphics.RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)
        val refract = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        // (externo, interno): o INTERNO roda primeiro. Primeiro desfoca, depois refrata a imagem já desfocada.
        val chain = android.graphics.RenderEffect.createChainEffect(refract, blurEffect).asComposeRenderEffect()
        cached = chain
        lastKey = key
        return chain
    }

    private companion object {
        const val AGSL = """
            uniform shader content;      // a cópia desfocada do fundo, do tamanho da peça
            uniform float2 size;
            uniform float radius;
            uniform float bevel;
            uniform float strength;
            uniform float chroma;

            // Distância assinada até a borda de um retângulo arredondado centrado na origem:
            // negativa dentro, zero na borda, positiva fora.
            float sdRoundRect(float2 p) {
                float2 q = abs(p) - size * 0.5 + radius;
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
            }

            half4 main(float2 coord) {
                float2 p = coord - size * 0.5;
                float depth = -sdRoundRect(p);                       // quanto falta para chegar à borda (positivo dentro)
                float t = clamp(1.0 - depth / bevel, 0.0, 1.0);      // 1 colado na borda, 0 a partir do fim do bisel
                float lens = t * t;                                  // curva suave: quase nada no meio, forte na borda

                // Direção "para fora" = gradiente da distância (diferença entre vizinhos de 1 px).
                float2 g = float2(
                    sdRoundRect(p + float2(1.0, 0.0)) - sdRoundRect(p - float2(1.0, 0.0)),
                    sdRoundRect(p + float2(0.0, 1.0)) - sdRoundRect(p - float2(0.0, 1.0))
                );
                float2 n = g / max(length(g), 0.0001);               // vetor de tamanho 1 (sem dividir por zero)

                // Amostra o fundo mais para DENTRO. Vermelho desvia menos e azul mais: a "franja" colorida do vidro.
                float2 lo = float2(0.5);
                float2 hi = size - 0.5;
                float amount = lens * strength;
                half4 cr = content.eval(clamp(coord - n * amount * (1.0 - chroma), lo, hi));
                half4 cg = content.eval(clamp(coord - n * amount, lo, hi));
                half4 cb = content.eval(clamp(coord - n * amount * (1.0 + chroma), lo, hi));
                return half4(cr.r, cg.g, cb.b, cg.a);
            }
        """
    }
}

/** Matriz de cor que deixa o fundo desfocado mais vivo (igual ao `saturate(1.5)` do motor das docks, um pouco mais suave). */
private val GlassSaturation = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.45f) })

/** Peça de vidro: cópia desfocada do fundo (com refração na borda) + película clara + reflexos + borda de luz. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    // Material 3: mesma forma, tamanho, conteúdo e clique; sem blur, reflexos ou borda de vidro.
    if (!LocalGlassFull.current) {
        val cs = MaterialTheme.colorScheme
        Box(
            modifier
                .then(if (onClick != null) Modifier.pressScale(0.95f) else Modifier)
                .shadow(elevation, shape)
                .clip(shape)
                .background(cs.surfaceContainerHigh)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            content = content
        )
        return
    }

    val backdrop = LocalBackdrop.current
    val dark = isDarkSurface()
    val cs = MaterialTheme.colorScheme
    val glassLayer = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val canBlur = Build.VERSION.SDK_INT >= 31 && backdrop != null
    // Só existe no Android 13+; abaixo disso o vidro continua com o desfoque simples de antes.
    val refraction = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassRefraction() else null }
    // Película com transparência VARIÁVEL: um pouco mais clara no alto (onde a luz bate) e mais transparente embaixo,
    // para o fundo desfocado aparecer sem o vidro virar um botão cinza. Sem desfoque real (Android 8–11), fica mais
    // opaca para o texto continuar legível.
    val tintBrush: Brush = if (canBlur) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.15f else 0.46f),
                Color.White.copy(alpha = if (dark) 0.05f else 0.26f)
            )
        )
    } else {
        SolidColor(cs.surfaceContainerHigh.copy(alpha = 0.90f))
    }
    // Contorno fino e direcional: brilho no canto de cima, quase apagado no meio e um reflexo discreto embaixo.
    // Mantém a paleta dinâmica/Material You, sem fixar o azul de outro projeto.
    val rim = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = if (dark) 0.50f else 0.80f),
            0.40f to Color.White.copy(alpha = if (dark) 0.05f else 0.18f),
            0.68f to cs.primary.copy(alpha = if (dark) 0.12f else 0.10f),
            1f to Color.White.copy(alpha = if (dark) 0.22f else 0.50f),
        )
    )
    // Reflexo suave na metade de cima (a "luz do teto"): dá volume sem blur extra nem animação contínua.
    val glassHighlight = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = if (dark && canBlur) 0.17f else 0.10f),
            0.40f to Color.Transparent,
            1f to cs.primary.copy(alpha = if (dark && canBlur) 0.05f else 0.03f),
        )
    )
    // Fio de luz do topo, logo dentro da borda: brilha em cima e some antes do meio. Só em cima de propósito
    // (sem luz embaixo), para a borda parecer fina em vez de um aro branco grosso.
    val innerRim = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = if (dark) 0.34f else 0.75f),
            0.30f to Color.White.copy(alpha = 0.02f),
            1f to Color.Transparent,
        )
    )
    Box(
        modifier
            .then(if (onClick != null) Modifier.pressScale(0.95f) else Modifier)
            // Sombra suave e espalhada (cor preta com pouca opacidade) em vez da sombra dura padrão do Android.
            // Botões de vidro sem elevação definida ganham uma sombra leve de 3 dp para destacar do fundo.
            .shadow(if (elevation > 0.dp) elevation else 3.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.30f))
            .clip(shape)
            .onGloballyPositioned { pos = it.positionInRoot() }
            .drawWithContent {
                val bd = backdrop
                // Raio real dos cantos desta peça (pílula = metade do lado menor), para a refração seguir a forma.
                val minSide = min(size.width, size.height)
                val radiusPx = ((shape as? CornerBasedShape)?.topStart?.toPx(size, this) ?: (minSide / 2f)).coerceIn(0f, minSide / 2f)
                if (canBlur && bd != null) {
                    val blurPx = 18.dp.toPx()
                    glassLayer.renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refraction != null) {
                        // Android 13+: desfoque + refração na borda (largura do bisel limitada para peças grandes não ficarem "derretidas").
                        val bevel = min(minSide * 0.45f, 20.dp.toPx()).coerceAtLeast(1f)
                        refraction.effect(size.width, size.height, radiusPx, bevel, bevel * 0.85f, 0.10f, blurPx)
                    } else {
                        BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    }
                    glassLayer.colorFilter = GlassSaturation                     // fundo mais vivo atrás do vidro
                    glassLayer.record {
                        // desloca a cópia do fundo para que o trecho certo fique atrás desta peça
                        translate(left = bd.origin.x - pos.x, top = bd.origin.y - pos.y) { drawLayer(bd.layer) }
                    }
                    drawLayer(glassLayer)
                }
                drawRect(tintBrush)
                drawRect(glassHighlight)
                // Fio de luz do topo, 1 dp para dentro da borda: simula a espessura do vidro.
                val inset = 1.dp.toPx()
                drawRoundRect(
                    brush = innerRim,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius((radiusPx - inset).coerceAtLeast(0f)),
                    style = Stroke(width = 0.75.dp.toPx())
                )
                drawContent()
            }
            .border(DockDims.GlassEdge, rim, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}


/** Botão quadrado-arredondado de vidro só com ícone (voltar, ampliar…). Mesmo formato da versão anterior. */
@Composable
fun GlassIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(modifier.size(52.dp), RoundedCornerShape(32.dp), onClick = onClick) {
        Icon(icon, description, Modifier.align(Alignment.Center).size(DockDims.IconLarge), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Ação de topo em vidro (ex.: "+ Adicionar"), com ícone opcional. */
@Composable
fun GlassAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    GlassSurface(modifier, RoundedCornerShape(26.dp), onClick = onClick) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 15.dp).align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(DockDims.IconMedium), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
    }
}

/** Item da barra inferior, versão compacta: só o ícone; o selecionado ganha uma pílula e mostra o nome ao lado. */
@Composable
fun NavItem(on: Boolean, icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // Apenas a selecao muda suavemente; mantemos a mesma forma, altura e efeito de vidro.
    val tint by animateColorAsState(
        targetValue = if (on) cs.onSurface else cs.onSurfaceVariant,
        animationSpec = tween(durationMillis = 320),
        label = "navIconColor"
    )
    val itemBackground by animateColorAsState(
        targetValue = if (on) cs.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
        animationSpec = tween(durationMillis = 220),
        label = "navItemBackground"
    )
    // "Pulinho" do ícone quando o item passa a ficar selecionado: encolhe um pouco e volta com mola.
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on) {
            pulse.snapTo(0.8f)
            pulse.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }
    Row(
        modifier.pressScale(0.92f).clip(CircleShape)
            .background(itemBackground)
            .clickable(onClick = onClick)
            .animateContentSize(animationSpec = tween(durationMillis = 220))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, Modifier.size(DockDims.IconMedium).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }, tint = tint)
        if (on) {
            // O nome aparece com um fade enquanto a pílula se alarga.
            val labelAlpha = remember { Animatable(0f) }
            LaunchedEffect(Unit) { labelAlpha.animateTo(1f, tween(durationMillis = 240)) }
            Spacer(Modifier.width(6.dp))
            Text(label, Modifier.graphicsLayer { alpha = labelAlpha.value }, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
        }
    }
}

/** Ícones que não existem no pacote básico, desenhados por texto de caminho (SVG). */
object DockIcons {
    private fun vec(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
            .build()

    val Gallery: ImageVector by lazy { vec("Gallery", "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z") }
    val Fullscreen: ImageVector by lazy { vec("Fullscreen", "M7,14H5v5h5v-2H7v-3zM5,10h2V7h3V5H5v5zM17,17h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z") }
    val FullscreenExit: ImageVector by lazy { vec("FullscreenExit", "M5,16h3v3h2v-5H5v2zM8,8H5v2h5V5H8v3zM14,19h2v-3h3v-2h-5v5zM16,8V5h-2v5h5V8h-3z") }
}
