package app.financas.ui.pluggy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.AppContainer
import app.financas.data.AccountEntity
import app.financas.data.AccountTransactionEntity
import app.financas.data.CardEntity
import app.financas.data.CardPurchaseEntity
import app.financas.data.ImportedPurchase
import app.financas.data.Snapshot
import app.financas.data.SyncAccount
import app.financas.data.SyncCard
import app.financas.domain.TxType
import app.financas.domain.ofx.ImportCandidate
import app.financas.domain.ofx.PlanOptions
import app.financas.domain.pluggy.PluggyBill
import app.financas.domain.pluggy.PluggyCandidate
import app.financas.domain.pluggy.PluggyPlanner
import app.financas.pluggy.PluggyAccount
import app.financas.pluggy.PluggyException
import app.financas.ui.importer.existingRecords
import app.financas.ui.importer.planContext
import app.financas.ui.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class SyncStep { LOADING, MAP, FETCHING, REVIEW, SAVING, DONE, FAILED }

/** Para onde vai uma conta da Pluggy: nova, uma existente (id) ou nenhuma. */
sealed interface SyncTarget {
    data object New : SyncTarget
    data class Existing(val id: Long) : SyncTarget
    data object Skip : SyncTarget
}

/** Uma conta da Pluggy na revisão, com o que será importado. */
data class SyncSection(
    val remote: PluggyAccount,
    val bankName: String?,
    val target: SyncTarget,
    val candidates: List<PluggyCandidate> = emptyList(),
    val bills: List<PluggyBill> = emptyList(),
    val closingDay: Int = 1,
    val dueDay: Int = 10,
    val error: String? = null,
) {
    val isCard get() = remote.isCard
}

data class SyncForm(
    val step: SyncStep = SyncStep.LOADING,
    val progress: String = "Conectando à Pluggy…",
    val error: String? = null,
    val sections: List<SyncSection> = emptyList(),
    val months: Int = 3,
    val adjustBalance: Boolean = true,
    val markPaidBills: Boolean = true,
    val suggestCategories: Boolean = true,
    val editing: Int? = null,
    val result: SyncResult? = null,
)

data class SyncResult(val transactions: Int, val newAccounts: Int, val newCards: Int, val paidInvoices: Int)

data class SyncUi(val form: SyncForm, val data: Snapshot, val syncedIds: Set<String>) {
    val active get() = form.sections.filter { it.target != SyncTarget.Skip }
    val all: List<ImportCandidate> get() = active.flatMap { s -> s.candidates.map { it.candidate } }
    val selected get() = all.count { it.selected }
    val withoutCategory get() = all.count { it.selected && it.categoryId == null }
    val duplicates get() = all.count { it.duplicate }
    /** Contas da Pluggy que ainda não foram sincronizadas (definem o período inicial). */
    val hasNewLinks get() = form.sections.any { it.target != SyncTarget.Skip && it.remote.id !in syncedIds }
}

class PluggySyncViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val store = container.pluggy
    private val client = container.pluggyClient
    private val form = MutableStateFlow(SyncForm())
    private var apiKey: String? = null

    val ui: StateFlow<SyncUi?> = combine(form, repo.snapshot, store.settings) { f, s, st -> SyncUi(f, s, st.syncedUntil.keys) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init { loadAccounts() }

    /** Passo 1: autentica e lista as contas e cartões de cada banco. */
    fun loadAccounts() {
        form.value = SyncForm()
        viewModelScope.launch {
            val settings = store.settings.value
            try {
                val key = client.authenticate(settings.clientId, settings.clientSecret).also { apiKey = it }
                val s = repo.snapshot.first()
                val sections = mutableListOf<SyncSection>()
                val names = mutableMapOf<String, String?>()
                settings.items.forEach { item ->
                    form.update { it.copy(progress = "Lendo ${item.name ?: "banco"}…") }
                    val info = runCatching { client.item(key, item.id) }.getOrNull()
                    names[item.id] = info?.connectorName ?: item.name
                    client.accounts(key, item.id).forEach { acc ->
                        sections += SyncSection(acc, names[item.id], defaultTarget(s, acc))
                    }
                }
                store.update { st -> st.copy(items = st.items.map { it.copy(name = names[it.id] ?: it.name) }) }
                form.update {
                    if (sections.isEmpty()) it.copy(step = SyncStep.FAILED, error = "Nenhuma conta encontrada nos bancos conectados.")
                    else it.copy(step = SyncStep.MAP, sections = sections)
                }
            } catch (e: PluggyException) {
                form.update { it.copy(step = SyncStep.FAILED, error = e.message) }
            }
        }
    }

    private fun defaultTarget(s: Snapshot, acc: PluggyAccount): SyncTarget {
        val link = PluggyPlanner.linkId(acc.id)
        val linked = if (acc.isCard) s.cards.firstOrNull { it.ofxAccountId == link }?.id else s.accounts.firstOrNull { it.ofxAccountId == link }?.id
        return linked?.let { SyncTarget.Existing(it) } ?: SyncTarget.New
    }

    fun setTarget(remoteId: String, target: SyncTarget) = form.update { f ->
        f.copy(sections = f.sections.map { if (it.remote.id == remoteId) it.copy(target = target) else it })
    }

    fun setMonths(m: Int) = form.update { it.copy(months = m) }
    fun setAdjustBalance(v: Boolean) = form.update { it.copy(adjustBalance = v) }
    fun setMarkPaid(v: Boolean) = form.update { it.copy(markPaidBills = v) }
    fun setSuggest(v: Boolean) = form.update { it.copy(suggestCategories = v) }
    fun back() = form.update { if (it.step == SyncStep.REVIEW) it.copy(step = SyncStep.MAP, editing = null) else it }

    /** Passo 2: busca transações e faturas e prepara a revisão. */
    fun fetch() {
        val f = form.value
        val key = apiKey ?: return loadAccounts()
        if (f.sections.none { it.target != SyncTarget.Skip }) {
            form.update { it.copy(error = "Escolha ao menos uma conta para importar.") }
            return
        }
        form.update { it.copy(step = SyncStep.FETCHING, error = null, progress = "Buscando transações…") }
        viewModelScope.launch {
            val s = repo.snapshot.first()
            val settings = store.settings.value
            val options = PlanOptions(skipDuplicates = true, suggestCategories = f.suggestCategories, detectInstallments = true)
            val meId = s.me?.id
            val categoryFor: (String?, Boolean) -> Long? = { pluggyCat, outflow ->
                PluggyPlanner.mapCategory(pluggyCat, outflow)?.let { name ->
                    s.categories.firstOrNull { it.name == name && it.type == if (outflow) TxType.OUT else TxType.IN }?.id
                }
            }
            var nextId = 0
            val sections = f.sections.map { sec ->
                if (sec.target == SyncTarget.Skip) return@map sec
                form.update { it.copy(progress = "Buscando ${sec.remote.name}…") }
                try {
                    val since = settings.syncedUntil[sec.remote.id]?.minusDays(10)
                        ?: LocalDate.now().minusMonths(f.months.toLong()).withDayOfMonth(1)
                    val txs = client.transactions(key, sec.remote.id, since)
                    val localId = (sec.target as? SyncTarget.Existing)?.id
                    if (!sec.isCard) {
                        val existing = localId?.let { existingRecords(s, false, it) }.orEmpty()
                        val planned = PluggyPlanner.planAccount(sec.remote.id, txs, planContext(s, false, existing, null), options, nextId, categoryFor)
                        nextId += planned.size
                        sec.copy(candidates = planned.map { it.validated(s, null) }, error = null)
                    } else {
                        val bills = runCatching { client.bills(key, sec.remote.id) }.getOrDefault(emptyList())
                        val existingCard = localId?.let { s.cardById[it] }
                        val (detectedClose, detectedDue) = PluggyPlanner.closingAndDueDays(sec.remote.closeDate, sec.remote.dueDate, bills)
                        val closing = existingCard?.closingDay ?: detectedClose
                        val due = existingCard?.dueDay ?: detectedDue
                        val existing = localId?.let { existingRecords(s, true, it) }.orEmpty()
                        val planned = PluggyPlanner.planCard(
                            sec.remote.id, txs, bills, closing, due,
                            contextFor = { inv -> planContext(s, true, existing, inv) },
                            options = options, firstId = nextId, categoryFor = categoryFor,
                        )
                        nextId += planned.size
                        sec.copy(candidates = planned.map { it.validated(s, meId) }, bills = bills, closingDay = closing, dueDay = due, error = null)
                    }
                } catch (e: PluggyException) {
                    sec.copy(error = e.message, candidates = emptyList())
                }
            }
            form.update { it.copy(step = SyncStep.REVIEW, sections = sections) }
        }
    }

    /** Categoria precisa ser do mesmo tipo da transação; compras de cartão começam com "Eu". */
    private fun PluggyCandidate.validated(s: Snapshot, meId: Long?): PluggyCandidate {
        val c = candidate
        val cat = c.categoryId?.takeIf { s.categoryById[it]?.type == c.type }
        return copy(candidate = c.copy(categoryId = cat, personIds = if (meId != null) setOf(meId) else emptySet()))
    }

    // ---- Revisão ----
    fun edit(id: Int?) = form.update { it.copy(editing = id) }

    fun updateCandidate(id: Int, transform: (ImportCandidate) -> ImportCandidate) = form.update { f ->
        f.copy(sections = f.sections.map { s ->
            s.copy(candidates = s.candidates.map { if (it.candidate.id == id) it.copy(candidate = transform(it.candidate)) else it })
        })
    }

    fun toggle(id: Int) = updateCandidate(id) { it.copy(selected = !it.selected) }

    fun setSectionSelected(remoteId: String, selected: Boolean) = form.update { f ->
        f.copy(sections = f.sections.map { s ->
            if (s.remote.id != remoteId) s
            else s.copy(candidates = s.candidates.map { p ->
                val c = p.candidate
                // Duplicadas e ignoradas só voltam se a pessoa marcar uma a uma.
                if (selected && (c.duplicate || c.ignoredReason != null)) p else p.copy(candidate = c.copy(selected = selected))
            })
        })
    }

    /** Faturas da Pluggy já vencidas, que serão marcadas como pagas. */
    fun paidInvoices(sec: SyncSection, today: LocalDate = LocalDate.now()): Map<YearMonth, LocalDate> =
        sec.bills.filter { it.dueDate.isBefore(today) }
            .associate { PluggyPlanner.billInvoice(it, sec.closingDay, sec.dueDay) to it.dueDate }

    /** Passo 3: grava tudo de uma vez. */
    fun commit() {
        val f = form.value
        form.update { it.copy(step = SyncStep.SAVING, progress = "Salvando…") }
        viewModelScope.launch {
            val s = repo.snapshot.first()
            var colorIndex = s.accounts.size + s.cards.size
            fun nextColor(): Int = Palette.choices[colorIndex++ % Palette.choices.size]
            val accounts = mutableListOf<SyncAccount>()
            val cards = mutableListOf<SyncCard>()
            var txCount = 0
            var paid = 0
            f.sections.filter { it.target != SyncTarget.Skip && it.error == null }.forEach { sec ->
                val link = PluggyPlanner.linkId(sec.remote.id)
                val localId = (sec.target as? SyncTarget.Existing)?.id
                val chosen = sec.candidates.filter { it.candidate.selected }
                txCount += chosen.size
                val name = displayName(sec)
                if (!sec.isCard) {
                    accounts += SyncAccount(
                        link = link,
                        accountId = localId,
                        newAccount = if (localId == null) AccountEntity(name = name, color = nextColor()) else null,
                        transactions = chosen.map { p ->
                            val c = p.candidate
                            AccountTransactionEntity(
                                accountId = localId ?: 0, description = c.description.trim().ifEmpty { c.rawMemo },
                                amount = c.amount, type = c.type, date = c.date, categoryId = c.categoryId,
                                fitId = c.fitId, importedMemo = c.rawMemo,
                            )
                        },
                        bankBalance = if (f.adjustBalance) sec.remote.balanceCents else null,
                    )
                } else {
                    val invoices = if (f.markPaidBills) paidInvoices(sec) else emptyMap()
                    paid += invoices.size
                    cards += SyncCard(
                        link = link,
                        cardId = localId,
                        newCard = if (localId == null) CardEntity(name = name, color = nextColor(), closingDay = sec.closingDay, dueDay = sec.dueDay) else null,
                        purchases = chosen.map { p ->
                            val c = p.candidate
                            val inst = c.installment
                            ImportedPurchase(
                                CardPurchaseEntity(
                                    cardId = localId ?: 0,
                                    description = c.description.trim().ifEmpty { c.rawMemo },
                                    totalAmount = if (inst != null) c.amount * inst.total else c.amount,
                                    type = c.type,
                                    date = p.purchaseDate,
                                    installments = inst?.total ?: 1,
                                    firstInstallment = inst?.number ?: 1,
                                    firstInvoice = p.invoice ?: YearMonth.from(c.date),
                                    categoryId = c.categoryId,
                                    fitId = c.fitId,
                                    importedMemo = c.rawMemo,
                                ),
                                c.personIds,
                            )
                        },
                        paidInvoices = invoices,
                    )
                }
            }
            try {
                repo.applySync(accounts, cards)
            } catch (e: Exception) {
                form.update { it.copy(step = SyncStep.REVIEW, error = "Não foi possível salvar: ${e.message}") }
                return@launch
            }
            val until = f.sections.filter { it.target != SyncTarget.Skip && it.error == null }.associate { sec ->
                sec.remote.id to (sec.candidates.maxOfOrNull { it.candidate.date } ?: LocalDate.now())
            }
            store.update { it.copy(lastSyncAt = System.currentTimeMillis(), syncedUntil = it.syncedUntil + until) }
            form.update {
                it.copy(
                    step = SyncStep.DONE,
                    result = SyncResult(txCount, accounts.count { a -> a.accountId == null }, cards.count { c -> c.cardId == null }, paid),
                )
            }
        }
    }

    companion object {
        /** "Nubank · Conta corrente" ou o nome do cartão, sem repetir o banco. */
        fun displayName(sec: SyncSection): String {
            val bank = sec.bankName?.trim().orEmpty()
            val name = sec.remote.name.trim()
            return when {
                bank.isEmpty() -> name
                name.contains(bank, ignoreCase = true) -> name
                else -> "$bank · $name"
            }.take(40)
        }
    }
}
