package com.dockliquida.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/*
 * NavBarScroll.kt
 * --------------------------------------------------------------------------
 * Decide quando a barra inferior flutuante deve sumir ou voltar, olhando a rolagem REAL do conteúdo.
 *
 * Como funciona (NestedScroll): toda lista/grade/coluna rolável avisa os "pais" do quanto rolou. Esta classe fica
 * no pai de todas as telas e recebe esses avisos sem atrapalhar ninguém (devolve Offset.Zero = "não consumi nada").
 *   • conteúdo avançando (dedo para cima)  -> passou do limite -> some
 *   • conteúdo voltando  (dedo para baixo) -> mostra
 * O limite (`thresholdPx`) evita que um tremidinha do dedo dispare a animação várias vezes.
 */
internal class NavBarScrollConnection(
    private val thresholdPx: Float,
    private val locked: () -> Boolean,              // true = não mexer na barra (ex.: teclado aberto, usuário digitando)
    private val setVisible: (Boolean) -> Unit
) : NestedScrollConnection {

    private var travelled = 0f                      // rolagem acumulada na direção atual (negativo = conteúdo avançando)

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (locked()) { travelled = 0f; return Offset.Zero }
        val dy = consumed.y                          // o que a lista de fato rolou (já descontado o que ela não aproveitou)
        if (dy != 0f) {
            // Mudou de direção? Recomeça a contagem: só uma intenção clara (rolar além do limite) troca o estado.
            if (travelled != 0f && (dy > 0f) != (travelled > 0f)) travelled = 0f
            travelled += dy
            if (travelled <= -thresholdPx) { setVisible(false); travelled = 0f }
            else if (travelled >= thresholdPx) { setVisible(true); travelled = 0f }
        }
        // Sobrou movimento do dedo para baixo que a lista não aproveitou = ela já está no topo: a barra volta.
        if (available.y > 0f) { setVisible(true); travelled = 0f }
        return Offset.Zero
    }
}
