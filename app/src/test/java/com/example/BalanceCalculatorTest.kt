package com.example

import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.ExpenseGroup
import com.example.data.ExpenseItem
import com.example.data.Formatters
import com.example.data.GroupType
import com.example.data.Member
import com.example.data.PaymentMethod
import com.example.data.SettlementItem
import com.example.data.SplitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BalanceCalculatorTest {

    @Test
    fun equalSplit_distributesRemainderPaiseExactly() {
        val splits = BalanceCalculator.computeEqualSplits(
            expenseId = "e1",
            totalPaise = 10000L, // ₹100.00
            participantIds = listOf("a", "b", "c"),
        )
        assertEquals(3, splits.size)
        assertEquals(10000L, splits.sumOf { it.sharePaise })
        assertEquals(3334L, splits[0].sharePaise)
        assertEquals(3333L, splits[1].sharePaise)
        assertEquals(3333L, splits[2].sharePaise)
    }

    @Test
    fun percentageSplit_validatesSumAndPreservesTotal() {
        val invalid = BalanceCalculator.computePercentageSplits(
            expenseId = "e2",
            totalPaise = 50000L,
            percentMap = mapOf("a" to 40.0, "b" to 40.0),
        )
        assertNull(invalid)

        val valid = BalanceCalculator.computePercentageSplits(
            expenseId = "e2",
            totalPaise = 100000L, // ₹1,000
            percentMap = mapOf("a" to 50.0, "b" to 30.0, "c" to 20.0),
        )
        assertNotNull(valid)
        assertEquals(100000L, valid!!.sumOf { it.sharePaise })
    }

    @Test
    fun exactSplit_rejectsMismatch() {
        val bad = BalanceCalculator.computeExactSplits(
            expenseId = "e3",
            totalPaise = 50000L,
            exactPaiseMap = mapOf("a" to 20000L, "b" to 25000L),
        )
        assertNull(bad)

        val good = BalanceCalculator.computeExactSplits(
            expenseId = "e3",
            totalPaise = 50000L,
            exactPaiseMap = mapOf("a" to 20000L, "b" to 30000L),
        )
        assertNotNull(good)
        assertEquals(50000L, good!!.sumOf { it.sharePaise })
    }

    @Test
    fun groupBalances_andSettlements_sumToZero() {
        val group = ExpenseGroup(
            id = "g1",
            name = "Test Trip",
            type = GroupType.TRIP,
            createdByUserId = "u1",
        )
        val members = listOf(
            Member(id = "m1", groupId = "g1", userId = "u1", displayName = "You", isCurrentUser = true),
            Member(id = "m2", groupId = "g1", userId = null, displayName = "Aarav"),
            Member(id = "m3", groupId = "g1", userId = null, displayName = "Priya"),
        )
        val exp = ExpenseItem(
            id = "e1",
            groupId = "g1",
            description = "Dinner",
            amountPaise = 90000L, // ₹900
            payerMemberId = "m1",
            category = ExpenseCategory.FOOD,
            splitMode = SplitMode.EQUAL,
            dateMillis = 1000L,
            splits = BalanceCalculator.computeEqualSplits("e1", 90000L, listOf("m1", "m2", "m3")),
        )
        val settlement = SettlementItem(
            id = "s1",
            groupId = "g1",
            fromMemberId = "m2",
            toMemberId = "m1",
            amountPaise = 30000L, // Aarav paid back ₹300
            paymentMethod = PaymentMethod.UPI,
            dateMillis = 2000L,
        )

        val summary = BalanceCalculator.computeGroupSummary(group, members, listOf(exp), listOf(settlement))
        assertEquals(0L, summary.memberLedgers.sumOf { it.netBalancePaise })
        assertEquals(30000L, summary.myNetBalancePaise) // Only Priya still owes ₹300
        assertEquals(1, summary.simplifiedDebts.size)
        assertEquals("m3", summary.simplifiedDebts.first().fromMemberId)
        assertEquals("m1", summary.simplifiedDebts.first().toMemberId)
        assertEquals(30000L, summary.simplifiedDebts.first().amountPaise)
    }

    @Test
    fun inrFormatter_usesIndianDigitGrouping() {
        assertEquals("₹1,25,450", Formatters.formatInr(12545000L))
        assertEquals("+₹1,500", Formatters.formatInr(150000L, showSign = true))
        assertEquals("-₹950.50", Formatters.formatInr(-95050L, showSign = true))
        assertEquals(125050L, Formatters.parseRupeesToPaise("1,250.50"))
    }
}
