package app.financas.ui.components

import android.content.Context
import android.content.Intent
import app.financas.domain.Dates
import app.financas.domain.Money
import java.time.YearMonth

/** Abre o menu do Android para enviar um texto (WhatsApp, SMS, e-mail...). */
fun shareText(context: Context, text: String, title: String = "Enviar cobrança") {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title))
}

/** Mensagem de cobrança com a parte da pessoa em cada cartão. */
fun chargeMessage(name: String, invoice: YearMonth, byCard: List<Pair<String, Long>>): String {
    val month = Dates.MONTHS[invoice.monthValue - 1]
    val lines = byCard.joinToString("\n") { (card, v) -> "• $card: ${Money.format(v)}" }
    val total = byCard.sumOf { it.second }
    return "Oi, $name! Sua parte nas faturas de $month:\n$lines\nTotal: ${Money.format(total)}"
}
