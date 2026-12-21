package com.dockliquida.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/*
 * Tokens.kt
 * --------------------------------------------------------------------------
 * Medidas compartilhadas da interface. Em vez de cada tela escolher o seu raio de canto ou espessura de borda
 * (antes havia 10 raios diferentes: 14, 16, 18, 20, 22, 24, 26...), o app usa uma escala curta. Assim cartões,
 * miniaturas e botões pequenos têm sempre a mesma "família" de curvas.
 */
object DockShapes {
    val Card = RoundedCornerShape(28.dp)    // cartões, painéis, diálogos e contêineres grandes
    val Tile = RoundedCornerShape(20.dp)    // miniaturas, imagens e itens dentro de um cartão
    val Small = RoundedCornerShape(16.dp)   // botões pequenos e caixinhas de ícone
}

object DockDims {
    val ScreenPadding = 20.dp               // margem lateral das telas
    val ItemGap = 10.dp                     // espaço entre itens de uma grade/lista
    val Hairline = 1.dp                     // contorno fino de superfícies sólidas (Material)
    val GlassEdge = 0.75.dp                 // contorno do vidro: mais fino que o das superfícies sólidas
    val IconSmall = 18.dp                   // ícone dentro de chip/botão pequeno
    val IconMedium = 22.dp                  // ícone de ação e da barra inferior
    val IconLarge = 24.dp                   // ícone de botão de vidro redondo
}
