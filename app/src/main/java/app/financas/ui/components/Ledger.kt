@file:OptIn(ExperimentalLayoutApi::class)

package app.financas.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.financas.data.CategoryEntity
import app.financas.data.LedgerItem
import app.financas.domain.TxType
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle

/** Linha de lançamento: ícone da categoria, descrição, origem e valor. */
@Composable
fun LedgerRow(item: LedgerItem, onClick: () -> Unit) {
    Surface(onClick = onClick, color = C.surface) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryTile(item.category)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        item.description, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    item.installmentLabel?.let { Tag(it, C.incomeSoft, C.income) }
                    if (item.category == null) Tag("Revisar", C.warnSoft, C.warn)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(lift(Color(item.sourceColor))))
                    val meta = listOfNotNull(item.sourceName, item.category?.name, item.peopleLabel?.takeIf { it.contains("+") })
                        .joinToString(" · ")
                    Text(meta, fontSize = 12.sp, color = C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                moneySigned(item.amount, item.type),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = NumberStyle, maxLines = 1,
                color = when {
                    item.ignored -> C.muted
                    item.type == TxType.IN -> C.income
                    else -> C.ink
                },
            )
        }
    }
}

/** Linha que pode ser arrastada: para a direita categoriza, para a esquerda exclui. */
@Composable
fun SwipeableLedgerRow(item: LedgerItem, onClick: () -> Unit, onCategorize: () -> Unit, onDelete: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onCategorize()
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val toStart = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(
                Modifier
                    .fillMaxSize()
                    .background(if (toStart) C.danger else C.income)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toStart) Arrangement.End else Arrangement.Start,
            ) {
                Icon(if (toStart) Icons.Outlined.DeleteOutline else Icons.AutoMirrored.Outlined.Label, null, tint = Color.White)
                Text(
                    if (toStart) "  Excluir" else "  Categoria",
                    color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                )
            }
        },
    ) {
        LedgerRow(item, onClick)
    }
}

/** Folha para escolher uma categoria do tipo informado. */
@Composable
fun CategoryPickerSheet(
    title: String,
    categories: List<CategoryEntity>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    FormSheet(title, onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            categories.forEach { c ->
                Pill(
                    c.name, c.id == selectedId, { onPick(c.id) }, filled = true,
                    leading = { Icon(categoryIcon(c.name), null, tint = if (c.id == selectedId) C.onAccent else lift(Color(c.color)), modifier = Modifier.size(16.dp)) },
                )
            }
        }
        if (categories.isEmpty()) {
            Text("Nenhuma categoria deste tipo. Crie em Mais › Categorias.", style = MaterialTheme.typography.bodyMedium, color = C.muted)
        }
    }
}
