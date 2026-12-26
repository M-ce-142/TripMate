package com.example.data

import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object BalanceCalculator {

    /**
     * Splits totalPaise equally across participantIds.
     * Distributes any remainder paise deterministically (1 paisa each to first N participants)
     * so the sum of splits strictly equals totalPaise.
     */
    fun computeEqualSplits(
        expenseId: String,
        totalPaise: Long,
        participantIds: List<String>,
    ): List<ExpenseSplit> {
        if (participantIds.isEmpty() || totalPaise <= 0L) return emptyList()
        val count = participantIds.size
        val base = totalPaise / count
        val remainder = (totalPaise % count).toInt()
        return participantIds.mapIndexed { index, memberId ->
            val share = base + if (index < remainder) 1L else 0L
            ExpenseSplit(
                id = UUID.randomUUID().toString(),
                expenseId = expenseId,
                memberId = memberId,
                sharePaise = share,
                percentageBasisPoints = null,
            )
        }
    }

    /**
     * Splits totalPaise according to percentage inputs (e.g. mapOf("a" to 50.0, "b" to 50.0)).
     * Returns null if percentages do not sum to 100.0 (within 0.05 tolerance).
     */
    fun computePercentageSplits(
        expenseId: String,
        totalPaise: Long,
        percentMap: Map<String, Double>,
    ): List<ExpenseSplit>? {
        val active = percentMap.filterValues { it > 0.0 }
        if (active.isEmpty() || totalPaise <= 0L) return null
        val sumPercent = active.values.sum()
        if (abs(sumPercent - 100.0) > 0.05) return null

        val entries = active.entries.toList()
        var allocated = 0L
        return entries.mapIndexed { index, (memberId, pct) ->
            val share = if (index == entries.lastIndex) {
                totalPaise - allocated
            } else {
                val computed = (totalPaise * pct / 100.0).roundToLong()
                allocated += computed
                computed
            }
            ExpenseSplit(
                id = UUID.randomUUID().toString(),
                expenseId = expenseId,
                memberId = memberId,
                sharePaise = share,
                percentageBasisPoints = (pct * 100.0).roundToLong().toInt(),
            )
        }
    }

    /**
     * Builds exact-amount splits. Returns null if the sum does not match totalPaise.
     */
    fun computeExactSplits(
        expenseId: String,
        totalPaise: Long,
        exactPaiseMap: Map<String, Long>,
    ): List<ExpenseSplit>? {
        val active = exactPaiseMap.filterValues { it > 0L }
        if (active.isEmpty() || totalPaise <= 0L) return null
        if (active.values.sum() != totalPaise) return null
        return active.map { (memberId, share) ->
            ExpenseSplit(
                id = UUID.randomUUID().toString(),
                expenseId = expenseId,
                memberId = memberId,
                sharePaise = share,
                percentageBasisPoints = null,
            )
        }
    }

    /**
     * Computes member ledgers and greedy minimum-transfer simplified debts for a single group.
     */
    fun computeGroupSummary(
        group: ExpenseGroup,
        members: List<Member>,
        expenses: List<ExpenseItem>,
        settlements: List<SettlementItem>,
    ): GroupSummary {
        val paidMap = mutableMapOf<String, Long>()
        val shareMap = mutableMapOf<String, Long>()
        val netMap = mutableMapOf<String, Long>()

        members.forEach {
            paidMap[it.id] = 0L
            shareMap[it.id] = 0L
            netMap[it.id] = 0L
        }

        var totalSpend = 0L
        expenses.forEach { exp ->
            totalSpend += exp.amountPaise
            paidMap[exp.payerMemberId] = (paidMap[exp.payerMemberId] ?: 0L) + exp.amountPaise
            netMap[exp.payerMemberId] = (netMap[exp.payerMemberId] ?: 0L) + exp.amountPaise

            exp.splits.forEach { split ->
                shareMap[split.memberId] = (shareMap[split.memberId] ?: 0L) + split.sharePaise
                netMap[split.memberId] = (netMap[split.memberId] ?: 0L) - split.sharePaise
            }
        }

        // Settlement: fromMember pays toMember, reducing from's debt (+net) and reducing to's credit (-net)
        settlements.forEach { settlement ->
            netMap[settlement.fromMemberId] = (netMap[settlement.fromMemberId] ?: 0L) + settlement.amountPaise
            netMap[settlement.toMemberId] = (netMap[settlement.toMemberId] ?: 0L) - settlement.amountPaise
        }

        val ledgers = members.map { member ->
            MemberLedger(
                memberId = member.id,
                displayName = member.displayName,
                totalPaidPaise = paidMap[member.id] ?: 0L,
                totalSharePaise = shareMap[member.id] ?: 0L,
                netBalancePaise = netMap[member.id] ?: 0L,
                avatarColorHex = member.avatarColorHex,
                isCurrentUser = member.isCurrentUser,
            )
        }.sortedByDescending { it.netBalancePaise }

        val simplifiedDebts = simplifyDebts(group.id, netMap)
        val currentMember = members.firstOrNull { it.isCurrentUser }
        val myNet = currentMember?.let { netMap[it.id] ?: 0L } ?: 0L

        return GroupSummary(
            group = group,
            members = members,
            expenses = expenses.sortedByDescending { it.dateMillis },
            settlements = settlements.sortedByDescending { it.dateMillis },
            totalSpendPaise = totalSpend,
            myNetBalancePaise = myNet,
            memberLedgers = ledgers,
            simplifiedDebts = simplifiedDebts,
        )
    }

    /**
     * Greedy debt simplification: matches largest debtor with largest creditor until settled.
     */
    fun simplifyDebts(groupId: String, netBalances: Map<String, Long>): List<PairwiseDebt> {
        val debtors = netBalances.filter { it.value < 0L }
            .map { it.key to abs(it.value) }
            .sortedByDescending { it.second }
            .toMutableList()
        val creditors = netBalances.filter { it.value > 0L }
            .map { it.key to it.value }
            .sortedByDescending { it.second }
            .toMutableList()

        val result = mutableListOf<PairwiseDebt>()
        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val (debtorId, debtAmt) = debtors[dIdx]
            val (creditorId, creditAmt) = creditors[cIdx]
            val settled = minOf(debtAmt, creditAmt)
            if (settled > 0L) {
                result.add(PairwiseDebt(groupId, debtorId, creditorId, settled))
            }
            val remDebt = debtAmt - settled
            val remCredit = creditAmt - settled
            if (remDebt == 0L) {
                dIdx++
            } else {
                debtors[dIdx] = debtorId to remDebt
            }
            if (remCredit == 0L) {
                cIdx++
            } else {
                creditors[cIdx] = creditorId to remCredit
            }
        }
        return result
    }

    /**
     * Aggregates per-person net balances with the current user across all groups.
     * Groups friends by normalized name (or email if present) so multi-group balances combine cleanly.
     */
    fun computePersonAggregates(summaries: List<GroupSummary>): List<PersonAggregateBalance> {
        data class MutableAgg(
            val displayName: String,
            val email: String,
            val phone: String,
            val color: Long,
            var netPaise: Long = 0L,
            var isSample: Boolean = true,
            val breakdown: MutableList<GroupDebtBreakdown> = mutableListOf(),
        )

        val aggMap = linkedMapOf<String, MutableAgg>()

        summaries.forEach { summary ->
            val myMember = summary.members.firstOrNull { it.isCurrentUser } ?: return@forEach
            val membersById = summary.members.associateBy { it.id }

            summary.simplifiedDebts.forEach { debt ->
                val isOwedToMe = debt.toMemberId == myMember.id
                val iOwe = debt.fromMemberId == myMember.id
                if (!isOwedToMe && !iOwe) return@forEach

                val otherId = if (isOwedToMe) debt.fromMemberId else debt.toMemberId
                val other = membersById[otherId] ?: return@forEach
                val signedAmount = if (isOwedToMe) debt.amountPaise else -debt.amountPaise

                val key = other.email.trim().lowercase().takeIf { it.isNotEmpty() }
                    ?: other.displayName.trim().lowercase()

                val existing = aggMap.getOrPut(key) {
                    MutableAgg(
                        displayName = other.displayName,
                        email = other.email,
                        phone = other.phoneNumber,
                        color = other.avatarColorHex,
                        isSample = other.isSampleData,
                    )
                }
                existing.netPaise += signedAmount
                if (!other.isSampleData) existing.isSample = false
                existing.breakdown.add(
                    GroupDebtBreakdown(
                        groupId = summary.group.id,
                        groupName = summary.group.name,
                        memberId = other.id,
                        myMemberId = myMember.id,
                        amountPaise = signedAmount,
                    )
                )
            }
        }

        return aggMap.values
            .filter { it.netPaise != 0L }
            .map {
                PersonAggregateBalance(
                    displayName = it.displayName,
                    email = it.email,
                    phoneNumber = it.phone,
                    avatarColorHex = it.color,
                    netWithMePaise = it.netPaise,
                    breakdownByGroup = it.breakdown.toList(),
                    isSampleData = it.isSample,
                )
            }
            .sortedByDescending { abs(it.netWithMePaise) }
    }

    fun expenseImpactForCurrentUser(expense: ExpenseItem, currentMemberId: String?): Long {
        if (currentMemberId == null) return 0L
        val paid = if (expense.payerMemberId == currentMemberId) expense.amountPaise else 0L
        val owed = expense.splits.firstOrNull { it.memberId == currentMemberId }?.sharePaise ?: 0L
        return paid - owed
    }

    fun buildCsvReport(summaries: List<GroupSummary>): String {
        val sb = StringBuilder()
        sb.appendLine("Group,Type,Date,Description,Category,Paid By / From,Amount (INR),Split Mode / To,Data Origin")
        summaries.forEach { summary ->
            val names = summary.members.associate { it.id to it.displayName }
            val origin = if (summary.group.isSampleData) "Sample" else "User"
            summary.expenses.forEach { exp ->
                val payer = names[exp.payerMemberId] ?: "Unknown"
                val amount = String.format(java.util.Locale.US, "%.2f", exp.amountPaise / 100.0)
                val desc = exp.description.replace(",", " ")
                val groupName = summary.group.name.replace(",", " ")
                sb.appendLine("$groupName,Expense,${Formatters.formatFullDate(exp.dateMillis)},$desc,${exp.category.label},$payer,$amount,${exp.splitMode.label},$origin")
            }
            summary.settlements.forEach { st ->
                val from = names[st.fromMemberId] ?: "Unknown"
                val to = names[st.toMemberId] ?: "Unknown"
                val amount = String.format(java.util.Locale.US, "%.2f", st.amountPaise / 100.0)
                val groupName = summary.group.name.replace(",", " ")
                sb.appendLine("$groupName,Settlement,${Formatters.formatFullDate(st.dateMillis)},Repayment (${st.paymentMethod.label}),Settlement,$from,$amount,$to,$origin")
            }
        }
        return sb.toString()
    }
}
