package pt.umaia.nutridespensa.ui.theme

import androidx.compose.ui.graphics.Color

/** Paleta do documento de design (NutriDespensa — Ecrãs e fluxo do MVP). */
object Nd {
    /** Verde principal: botões, seleção, barras OK. */
    val Green = Color(0xFF2F7D4F)
    /** Verde escuro: texto sobre fundos claros, separador ativo. */
    val GreenDark = Color(0xFF1F5A38)
    /** Fundo de elementos selecionados (chips, cartões). */
    val GreenSoft = Color(0xFFE3EFE6)

    /** Texto principal. */
    val Ink = Color(0xFF17221B)
    /** Texto normal. */
    val Text = Color(0xFF2B332D)
    /** Etiquetas dos campos. */
    val Label = Color(0xFF4D5850)
    /** Texto secundário. */
    val Muted = Color(0xFF5B665E)

    /** Contorno de campos e chips (contraste 3,6 no branco). */
    val Border = Color(0xFF7F8A82)
    /** Contornos e ícones apagados. */
    val Off = Color(0xFFB9C2BA)
    /** Fundo das barras de progresso: vê-se no branco e nas caixas cinzentas. */
    val Track = Color(0xFFC6CEC7)
    /** Linhas divisórias. */
    val Divider = Color(0xFFE1E6E1)
    /** Caixas cinzentas (cartões, blocos de informação). */
    val Box = Color(0xFFECEEEB)

    /** Laranja: falta, excesso, avisos e campos por confirmar. Lê-se em letra pequena, também nas caixas cinzentas. */
    val Orange = Color(0xFFA34A10)
    val OrangeText = Color(0xFF7A3A0E)
    val OrangeBg = Color(0xFFFFF1E5)
    val OrangeField = Color(0xFFFFF6EF)

    /** Vermelho: só para erros e para apagar. */
    val Red = Color(0xFFB3261E)
    val RedText = Color(0xFF8C1D18)
    val RedBg = Color(0xFFFDEDEB)

    /** Faixa “Sem rede”. */
    val OfflineBg = Color(0xFFEEF1F5)
    val OfflineBorder = Color(0xFF5B6B7D)
    val OfflineText = Color(0xFF2C3A4A)

    /** Barra de energia (neutra). */
    val Neutral = Color(0xFF4D5850)
}
