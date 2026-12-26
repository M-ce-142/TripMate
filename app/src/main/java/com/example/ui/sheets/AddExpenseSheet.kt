package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.ExpenseItem
import com.example.data.ExpenseSplit
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.data.SplitMode
import com.example.ui.components.AvatarCircle
import com.example.ui.components.SampleDataBadge
import com.example.ui.theme.TripMateThemeTokens
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseSheet(
    groupSummaries: List<GroupSummary>,
    initialGroupId: String? = null,
    editingExpense: ExpenseItem? = null,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        groupId: String,
        description: String,
        amountPaise: Long,
        payerId: String,
        category: ExpenseCategory,
        splitMode: SplitMode,
        dateMillis: Long,
        notes: String,
        isSample: Boolean,
        splits: List<ExpenseSplit>,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialSummary = groupSummaries.firstOrNull { it.group.id == (editingExpense?.groupId ?: initialGroupId) }
        ?: groupSummaries.firstOrNull()

    if (initialSummary == null) {
        onDismiss()
        return
    }

    var selectedGroupId by remember { mutableStateOf(initialSummary.group.id) }
    val activeSummary = groupSummaries.firstOrNull { it.group.id == selectedGroupId } ?: initialSummary
    val members = activeSummary.members

    var description by remember { mutableStateOf(editingExpense?.description.orEmpty()) }
    var amountInput by remember {
        mutableStateOf(editingExpense?.let { Formatters.paiseToInputString(it.amountPaise) }.orEmpty())
    }
    var payerId by remember(selectedGroupId) {
        mutableStateOf(
            editingExpense?.takeIf { it.groupId == selectedGroupId }?.payerMemberId
                ?: members.firstOrNull { it.isCurrentUser }?.id
                ?: members.first().id
        )
    }
    var category by remember { mutableStateOf(editingExpense?.category ?: ExpenseCategory.FOOD) }
    var splitMode by remember { mutableStateOf(editingExpense?.splitMode ?: SplitMode.EQUAL) }
    var dateMillis by remember { mutableLongStateOf(editingExpense?.dateMillis ?: System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(editingExpense?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val selectedIds = remember(selectedGroupId) {
        val map = mutableStateMapOf<String, Boolean>()
        val existingSet = editingExpense?.takeIf { it.groupId == selectedGroupId }?.splits?.map { it.memberId }?.toSet()
        members.forEach { m ->
            map[m.id] = existingSet?.contains(m.id) ?: true
        }
        map
    }
    val exactInputs = remember(selectedGroupId) {
        val map = mutableStateMapOf<String, String>()
        if (editingExpense != null && editingExpense.groupId == selectedGroupId && editingExpense.splitMode == SplitMode.EXACT) {
            editingExpense.splits.forEach { sp ->
                map[sp.memberId] = Formatters.paiseToInputString(sp.sharePaise)
            }
        }
        map
    }
    val percentInputs = remember(selectedGroupId) {
        val map = mutableStateMapOf<String, String>()
        if (editingExpense != null && editingExpense.groupId == selectedGroupId && editingExpense.splitMode == SplitMode.PERCENT) {
            editingExpense.splits.forEach { sp ->
                sp.percentageBasisPoints?.let { bp ->
                    map[sp.memberId] = if (bp % 100 == 0) "${bp / 100}" else "${bp / 100.0}"
                }
            }
        }
        map
    }

    val amountPaise = Formatters.parseRupeesToPaise(amountInput) ?: 0L
    val ext = TripMateThemeTokens.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = if (editingExpense == null) "Add Expense" else "Edit Expense",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Amounts in INR (₹) • Stored locally",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (activeSummary.group.isSampleData) {
                            SampleDataBadge()
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Group picker (if multiple groups and not editing)
            if (groupSummaries.size > 1 && editingExpense == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Group", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        groupSummaries.forEach { summary ->
                            FilterChip(
                                selected = summary.group.id == selectedGroupId,
                                onClick = { selectedGroupId = summary.group.id },
                                label = { Text(summary.group.name) },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it; errorMessage = null },
                label = { Text("Description") },
                placeholder = { Text("e.g., Dinner at Agashiye, Hotel stay") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_description_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it; errorMessage = null },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expense_amount_input"),
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Formatters.formatShortDate(dateMillis))
                }
            }

            // Category picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            leadingIcon = {
                                Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }

            // Payer picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Paid by", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    members.forEach { member ->
                        FilterChip(
                            selected = payerId == member.id,
                            onClick = { payerId = member.id },
                            label = { Text(if (member.isCurrentUser) "You" else member.displayName.substringBefore(" ")) },
                        )
                    }
                }
            }

            // Split mode selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Split method", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SplitMode.entries.forEach { mode ->
                        FilterChip(
                            selected = splitMode == mode,
                            onClick = { splitMode = mode; errorMessage = null },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Text(
                    text = splitMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Split breakdown card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (splitMode) {
                        SplitMode.EQUAL -> {
                            val each = if (amountPaise > 0 && members.isNotEmpty()) amountPaise / members.size else 0L
                            Text(
                                text = "Split equally among all ${members.size} members",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (amountPaise > 0) {
                                    "${Formatters.formatInr(each, trimZeroDecimals = false)} per person"
                                } else {
                                    "Enter an amount above to preview each share."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.owedText,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        SplitMode.SELECTED -> {
                            val chosen = members.filter { selectedIds[it.id] == true }
                            val each = if (amountPaise > 0 && chosen.isNotEmpty()) amountPaise / chosen.size else 0L
                            Text(
                                text = "${chosen.size} of ${members.size} selected" +
                                    if (amountPaise > 0 && chosen.isNotEmpty()) " • ${Formatters.formatInr(each, trimZeroDecimals = false)} each" else "",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.owedText,
                            )
                            members.forEach { member ->
                                val checked = selectedIds[member.id] == true
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { selectedIds[member.id] = it },
                                    )
                                    AvatarCircle(member.displayName, member.avatarColorHex, size = 30.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = if (member.isCurrentUser) "${member.displayName} (You)" else member.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (checked && amountPaise > 0 && chosen.isNotEmpty()) {
                                        Text(
                                            text = Formatters.formatInr(each),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }

                        SplitMode.EXACT -> {
                            val enteredPaise = members.sumOf { Formatters.parseRupeesToPaise(exactInputs[it.id].orEmpty()) ?: 0L }
                            val diff = amountPaise - enteredPaise
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Assigned: ${Formatters.formatInr(enteredPaise)}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when {
                                        amountPaise <= 0L -> "Enter total ₹"
                                        diff == 0L -> "Exact match"
                                        diff > 0L -> "${Formatters.formatInr(diff)} left"
                                        else -> "${Formatters.formatInr(-diff)} over"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (diff == 0L && amountPaise > 0L) ext.owedText else ext.oweText,
                                )
                            }
                            members.forEach { member ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AvatarCircle(member.displayName, member.avatarColorHex, size = 30.dp)
                                    Text(
                                        text = if (member.isCurrentUser) "You" else member.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = exactInputs[member.id].orEmpty(),
                                        onValueChange = { exactInputs[member.id] = it; errorMessage = null },
                                        placeholder = { Text("0") },
                                        prefix = { Text("₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(120.dp),
                                    )
                                }
                            }
                        }

                        SplitMode.PERCENT -> {
                            val totalPct = members.sumOf { percentInputs[it.id]?.toDoubleOrNull() ?: 0.0 }
                            val remaining = 100.0 - totalPct
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Total: ${String.format(java.util.Locale.US, "%.1f", totalPct)}%", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (abs(remaining) <= 0.05) "Balanced (100%)" else "${String.format(java.util.Locale.US, "%.1f", remaining)}% left",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (abs(remaining) <= 0.05) ext.owedText else ext.oweText,
                                )
                            }
                            members.forEach { member ->
                                val pct = percentInputs[member.id]?.toDoubleOrNull() ?: 0.0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AvatarCircle(member.displayName, member.avatarColorHex, size = 30.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (member.isCurrentUser) "You" else member.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        if (amountPaise > 0 && pct > 0) {
                                            Text(
                                                text = Formatters.formatInr((amountPaise * pct / 100.0).toLong()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = percentInputs[member.id].orEmpty(),
                                        onValueChange = { percentInputs[member.id] = it; errorMessage = null },
                                        placeholder = { Text("0") },
                                        suffix = { Text("%") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(108.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                )
            }

            Button(
                onClick = {
                    if (description.isBlank()) {
                        errorMessage = "Please enter an expense description."
                        return@Button
                    }
                    if (amountPaise <= 0L) {
                        errorMessage = "Please enter a valid INR amount greater than zero."
                        return@Button
                    }
                    val targetId = editingExpense?.id ?: UUID.randomUUID().toString()
                    val computedSplits = when (splitMode) {
                        SplitMode.EQUAL -> BalanceCalculator.computeEqualSplits(
                            targetId,
                            amountPaise,
                            members.map { it.id },
                        )
                        SplitMode.SELECTED -> {
                            val chosen = members.filter { selectedIds[it.id] == true }.map { it.id }
                            if (chosen.isEmpty()) {
                                errorMessage = "Select at least one member for the split."
                                return@Button
                            }
                            BalanceCalculator.computeEqualSplits(targetId, amountPaise, chosen)
                        }
                        SplitMode.EXACT -> {
                            val map = members.associate { it.id to (Formatters.parseRupeesToPaise(exactInputs[it.id].orEmpty()) ?: 0L) }
                            val result = BalanceCalculator.computeExactSplits(targetId, amountPaise, map)
                            if (result == null) {
                                errorMessage = "Custom amounts must add up exactly to ${Formatters.formatInr(amountPaise)}."
                                return@Button
                            }
                            result
                        }
                        SplitMode.PERCENT -> {
                            val map = members.associate { it.id to (percentInputs[it.id]?.toDoubleOrNull() ?: 0.0) }
                            val result = BalanceCalculator.computePercentageSplits(targetId, amountPaise, map)
                            if (result == null) {
                                errorMessage = "Percentages must add up to 100%."
                                return@Button
                            }
                            result
                        }
                    }

                    onSave(
                        editingExpense?.id,
                        selectedGroupId,
                        description.trim(),
                        amountPaise,
                        payerId,
                        category,
                        splitMode,
                        dateMillis,
                        notes.trim(),
                        activeSummary.group.isSampleData,
                        computedSplits,
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_expense_button"),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (editingExpense == null) "Save Expense" else "Update Expense")
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { dateMillis = it }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
