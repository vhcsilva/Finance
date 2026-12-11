package app.financas.domain.pluggy

import app.financas.domain.TxType
import app.financas.domain.ofx.ExistingRecord
import app.financas.domain.ofx.PlanContext
import app.financas.domain.ofx.PlanOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PluggyPlannerTest {

    private val noCategory: (String?, Boolean) -> Long? = { _, _ -> null }
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun bankDirectionComesFromType() {
        val txs = listOf(
            PluggyTx("1", "PIX RECEBIDO JOAO", 15000, "CREDIT", d("2026-11-03")),
            PluggyTx("2", "SUPERMERCADO", -8990, "DEBIT", d("2026-11-04")),
            PluggyTx("3", "AGENDADO", -1000, "DEBIT", d("2026-11-30"), status = "PENDING"),
        )
        val out = PluggyPlanner.planAccount("acc", txs, PlanContext(false, emptyList(), emptyList()), PlanOptions(), 0, noCategory)
        assertEquals(2, out.size)
        assertEquals(TxType.IN, out[0].candidate.type)
        assertEquals(15000L, out[0].candidate.amount)
        assertEquals(TxType.OUT, out[1].candidate.type)
        assertEquals("pluggy:2", out[1].candidate.fitId)
    }

    @Test
    fun bankSkipsAlreadyImportedById() {
        val txs = listOf(PluggyTx("9", "LUZ", -12000, "DEBIT", d("2026-11-10")))
        val existing = listOf(ExistingRecord("pluggy:9", d("2026-11-10"), 12000, TxType.OUT, "LUZ"))
        val out = PluggyPlanner.planAccount("acc", txs, PlanContext(false, existing, emptyList()), PlanOptions(), 0, noCategory)
        assertTrue(out.single().candidate.duplicate)
        assertFalse(out.single().candidate.selected)
    }

    @Test
    fun cardUsesBillInvoiceAndKeepsOnlyFirstInstallment() {
        val bills = listOf(
            PluggyBill("b10", d("2026-10-15"), d("2026-10-08"), 0),
            PluggyBill("b11", d("2026-11-15"), d("2026-11-08"), 0),
        )
        val txs = listOf(
            PluggyTx("a", "LOJA X", 10000, "DEBIT", d("2026-09-20"), installmentNumber = 1, totalInstallments = 3, billId = "b10"),
            PluggyTx("b", "LOJA X", 10000, "DEBIT", d("2026-10-20"), installmentNumber = 2, totalInstallments = 3, billId = "b11"),
            PluggyTx("c", "PAGAMENTO RECEBIDO", -50000, "CREDIT", d("2026-10-15"), billId = "b11"),
            PluggyTx("d", "PADARIA", 1550, "DEBIT", d("2026-11-20")),
        )
        val out = PluggyPlanner.planCard(
            "card", txs, bills, closingDay = 8, dueDay = 15,
            contextFor = { PlanContext(true, emptyList(), emptyList(), invoice = it) },
            options = PlanOptions(), firstId = 100, categoryFor = noCategory,
        )
        val byFit = out.associateBy { it.candidate.fitId }
        assertEquals(YearMonth.of(2026, 10), byFit["pluggy:a"]!!.invoice)
        assertEquals(3, byFit["pluggy:a"]!!.candidate.installment!!.total)
        assertTrue(byFit["pluggy:a"]!!.candidate.selected)
        // 2/3 já sai da 1/3: não importa de novo
        assertFalse(byFit["pluggy:b"]!!.candidate.selected)
        // pagamento da fatura não entra como compra
        assertFalse(byFit["pluggy:c"]!!.candidate.selected)
        assertEquals(TxType.IN, byFit["pluggy:c"]!!.candidate.type)
        // compra na fatura aberta: calculada pelo fechamento (dia 20 > dia 8 → fatura de dezembro)
        assertEquals(YearMonth.of(2026, 12), byFit["pluggy:d"]!!.invoice)
        assertEquals(TxType.OUT, byFit["pluggy:d"]!!.candidate.type)
        assertEquals(out.map { it.candidate.id }.toSet().size, out.size)
    }

    @Test
    fun closingAndDueDays() {
        assertEquals(8 to 15, PluggyPlanner.closingAndDueDays(d("2026-12-08"), d("2026-12-15"), emptyList()))
        val bills = listOf(PluggyBill("x", d("2026-11-20"), null, 0))
        assertEquals(13 to 20, PluggyPlanner.closingAndDueDays(null, null, bills))
        assertEquals(YearMonth.of(2026, 11), PluggyPlanner.billInvoice(bills[0], 13, 20))
        assertEquals(YearMonth.of(2026, 10), PluggyPlanner.billInvoice(PluggyBill("y", d("2026-11-05"), null, 0), 28, 5))
    }

    @Test
    fun categoryMapping() {
        assertEquals("Alimentação", PluggyPlanner.mapCategory("Groceries", true))
        assertEquals("Transferência", PluggyPlanner.mapCategory("Transfer - PIX", true))
        assertEquals("Entre minhas contas", PluggyPlanner.mapCategory("Same person transfer - PIX", false))
        assertEquals("Salário", PluggyPlanner.mapCategory("Salary", false))
        assertNull(PluggyPlanner.mapCategory("Doctor", true)) // "DOC" não pode virar transferência
        assertNull(PluggyPlanner.mapCategory(null, true))
    }
}
