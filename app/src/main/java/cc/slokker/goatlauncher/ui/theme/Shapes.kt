package cc.slokker.goatlauncher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Cantos da interface: arredondados, mas discretos, e os mesmos da GoatTV (ItvShapes). As Definições e todos os menus e
 * janelas usam estes: 12 nos painéis, 8 nas linhas. Mudar aqui muda a app toda.
 */
object GoatShapes {
    /** Painéis laterais, guia, definições, cartões grandes (erro, ativação, HUD). */
    val Panel = RoundedCornerShape(PanelRadius)

    /** Linhas de lista, campos de texto, botões, chips e cápsulas de estado. */
    val Control = RoundedCornerShape(ControlRadius)

    /** Etiquetas, células do guia, teclas. */
    val Small = RoundedCornerShape(4.dp)

    /**
     * A barra dos separadores, com [BarPadding] à volta dos botões: o raio dos controlos mais esse espaço, para os
     * cantos de fora acompanharem os de dentro.
     */
    val Bar = RoundedCornerShape(ControlRadius + BarPadding)

    /** Um grupo de linhas nas Definições, com [GroupPadding] à volta delas (os cantos de fora acompanham os das linhas). */
    val Group = RoundedCornerShape(ControlRadius + GroupPadding)
}

/** Espaço entre a barra dos separadores e os botões lá dentro. */
val BarPadding = 5.dp

/** Espaço entre a borda de um grupo das Definições e as linhas lá dentro. */
val GroupPadding = 4.dp

/** Raio dos controlos (também o do brilho de foco, que tem de coincidir). */
val ControlRadius = 8.dp
val PanelRadius = 12.dp
