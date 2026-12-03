package app.financas.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.QuestionMark
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.financas.data.CategoryEntity
import app.financas.domain.Money
import app.financas.domain.TxType
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import java.text.Normalizer

/** Quando verdadeiro, valores aparecem como "R$ ••••". */
val LocalHideValues = compositionLocalOf { false }

/** Valor formatado, respeitando "ocultar valores". */
@Composable
fun money(cents: Long): String = if (LocalHideValues.current) "R$ ••••" else Money.format(cents)

@Composable
fun moneySigned(cents: Long, type: TxType): String =
    if (LocalHideValues.current) (if (type == TxType.IN) "+ " else "− ") + "R$ ••••" else Money.signed(cents, type)

/** "R$ 2,6 mil" / "R$ 840". */
@Composable
fun moneyShort(cents: Long): String {
    if (LocalHideValues.current) return "••••"
    val reais = cents / 100.0
    val abs = kotlin.math.abs(reais)
    val sign = if (reais < 0) "− " else ""
    return when {
        abs >= 1_000_000 -> sign + "R$ " + String.format("%.1f", abs / 1_000_000).replace('.', ',') + " mi"
        abs >= 10_000 -> sign + "R$ " + Math.round(abs / 1000) + " mil"
        abs >= 1_000 -> sign + "R$ " + String.format("%.1f", abs / 1000).replace('.', ',') + " mil"
        else -> sign + "R$ " + Math.round(abs)
    }
}

/** Valor com sinal: "+ R$ 1,00" ou "− R$ 1,00" (sem sinal para zero). */
@Composable
fun moneyNet(cents: Long): String = when {
    LocalHideValues.current -> "R$ ••••"
    cents > 0 -> "+ " + Money.format(cents)
    else -> Money.format(cents)
}

/** Cartão branco arredondado, base de quase todos os blocos. */
@Composable
fun Block(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    color: Color = C.surface,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(padding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

/** Título de seção com ação opcional à direita. */
@Composable
fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null, trailing: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = C.ink, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = C.muted, modifier = Modifier.padding(end = 12.dp))
        if (action != null && onAction != null) {
            androidx.compose.material3.TextButton(onClick = onAction) {
                Text(action, style = MaterialTheme.typography.labelMedium, color = C.accentText)
            }
        }
    }
}

/** Quadrado arredondado com ícone colorido. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, background: Color, size: Dp = 40.dp, corner: Dp = 12.dp, dashed: Boolean = false) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(background)
            .then(if (dashed) Modifier.border(1.5.dp, C.warn, RoundedCornerShape(corner)) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Ícone da categoria, deduzido pelo nome. */
fun categoryIcon(name: String?): ImageVector {
    if (name == null) return Icons.Outlined.QuestionMark
    val n = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    return when {
        n.contains("aliment") || n.contains("mercado") -> Icons.Outlined.ShoppingCart
        n.contains("restaur") || n.contains("delivery") || n.contains("comida") -> Icons.Outlined.Restaurant
        n.contains("morad") || n.contains("casa") || n.contains("aluguel") -> Icons.Outlined.Home
        n.contains("transp") || n.contains("carro") || n.contains("combust") -> Icons.Outlined.DirectionsCar
        n.contains("saude") || n.contains("farm") -> Icons.Outlined.Favorite
        n.contains("lazer") -> Icons.Outlined.TheaterComedy
        n.contains("compra") || n.contains("roupa") -> Icons.Outlined.LocalMall
        n.contains("assinat") || n.contains("streaming") -> Icons.Outlined.Subscriptions
        n.contains("educ") || n.contains("escola") || n.contains("curso") -> Icons.Outlined.School
        n.contains("fatura") -> Icons.Outlined.CreditCard
        n.contains("transf") || n.contains("entre minhas") -> Icons.Outlined.SwapHoriz
        n.contains("salario") || n.contains("renda") -> Icons.Outlined.Payments
        n.contains("reembolso") || n.contains("estorno") -> Icons.AutoMirrored.Outlined.Undo
        n.contains("invest") || n.contains("reserva") || n.contains("poupan") -> Icons.Outlined.Savings
        n.contains("pet") -> Icons.Outlined.Pets
        n.contains("viag") -> Icons.Outlined.Flight
        n.contains("filho") || n.contains("crianca") -> Icons.Outlined.ChildCare
        n.contains("conta") || n.contains("luz") || n.contains("energia") -> Icons.Outlined.Bolt
        n.contains("rendimento") -> Icons.AutoMirrored.Outlined.TrendingUp
        n.contains("imposto") || n.contains("taxa") -> Icons.AutoMirrored.Outlined.ReceiptLong
        else -> Icons.Outlined.Category
    }
}

/** Ícone da categoria em um quadrado com a cor dela (tracejado quando não há categoria). */
@Composable
fun CategoryTile(category: CategoryEntity?, size: Dp = 42.dp) {
    if (category == null) {
        IconTile(Icons.Outlined.QuestionMark, C.warn, C.surface, size, 14.dp, dashed = true)
    } else {
        val color = Color(category.color)
        IconTile(categoryIcon(category.name), lift(color), color.copy(alpha = if (C.isDark) 0.22f else 0.12f), size, 14.dp)
    }
}

/** Clareia cores escuras no tema escuro para manter o contraste. */
@Composable
fun lift(color: Color): Color = if (C.isDark) androidx.compose.ui.graphics.lerp(color, Color.White, 0.45f) else color

/** Etiqueta pequena (ex.: "2/6", "pendente"). */
@Composable
fun Tag(text: String, background: Color = C.lineSoft, color: Color = C.inkSoft) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Pílula de status (ex.: "Fechada", "Vence em 3 dias"). */
@Composable
fun StatusPill(text: String, background: Color, color: Color) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

data class DonutSlice(val value: Float, val color: Color)

/** Rosca de proporções com um texto no centro. */
@Composable
fun Donut(slices: List<DonutSlice>, size: Dp, stroke: Dp, center: @Composable ColumnScope.() -> Unit) {
    val track = C.lineSoft
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(size)
                .semantics { contentDescription = "Gráfico de rosca" }
        ) {
            val sw = stroke.toPx()
            val d = this.size.minDimension - sw
            val topLeft = Offset(sw / 2, sw / 2)
            val arcSize = Size(d, d)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(sw))
            val total = slices.sumOf { it.value.toDouble() }.toFloat()
            if (total > 0f) {
                var start = -90f
                slices.forEach { s ->
                    val sweep = s.value / total * 360f
                    val gap = if (slices.size > 1) 1.6f else 0f
                    if (sweep - gap > 0.3f) {
                        drawArc(s.color, start + gap / 2, sweep - gap, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Butt))
                    }
                    start += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = center)
    }
}

/** Barra de progresso horizontal. */
@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, track: Color = C.lineSoft) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(track)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(color)
        )
    }
}

/** Barra dividida em partes proporcionais (ex.: quem paga a fatura). */
@Composable
fun StackedBar(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val total = parts.sumOf { it.first.toDouble() }.toFloat()
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (total <= 0f) {
            Box(Modifier.fillMaxWidth().fillMaxHeight().background(C.lineSoft))
        } else {
            parts.filter { it.first > 0f }.forEach { (v, c) ->
                Box(
                    Modifier
                        .weight(v / total)
                        .fillMaxHeight()
                        .background(c)
                )
            }
        }
    }
}

/** Linha de navegação: ícone, título, subtítulo e seta. */
@Composable
fun NavRow(
    icon: ImageVector,
    tint: Color,
    tileColor: Color,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    subtitleColor: Color = C.muted,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconTile(icon, tint, tileColor, 38.dp, 12.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = C.ink, fontSize = 15.sp)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (trailing != null) trailing() else Icon(Icons.Outlined.ChevronRight, null, tint = C.muted)
        }
    }
}

/** Número em destaque com rótulo pequeno acima. */
@Composable
fun Metric(label: String, value: String, color: Color, labelColor: Color = C.muted, modifier: Modifier = Modifier, size: Int = 15) {
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = labelColor, maxLines = 1)
        Text(value, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = color, style = NumberStyle, maxLines = 1)
    }
}
