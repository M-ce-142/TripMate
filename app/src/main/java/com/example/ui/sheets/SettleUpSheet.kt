package com.example.ui.sheets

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.data.PaymentMethod

data class SettlePrefill(
    val groupId: String,
    val fromMemberId: String? = null,
    val toMemberId: String? = null,
    val amountPaise: Long? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettleUpSheet(
    groupSummaries: List<GroupSummary>,
    prefill: SettlePrefill? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        groupId: String,
        fromMemberId: String,
        toMemberId: String,
        amountPaise: Long,
        paymentMethod: PaymentMethod,
        dateMillis: Long,
        note: String,
        isSample: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialSummary = groupSummaries.firstOrNull { it.group.id == prefill?.groupId }
        ?: groupSummaries.firstOrNull()
    if (initialSummary == null) {
        onDismiss()
        return
    }

    var selectedGroupId by remember { mutableStateOf(initialSummary.group.id) }
    val activeSummary = groupSummaries.firstOrNull { it.group.id == selectedGroupId } ?: initialSummary
    val members = activeSummary.members

    var fromMemberId by remember(selectedGroupId) {
        mutableStateOf(
            prefill?.takeIf { it.groupId == selectedGroupId }?.fromMemberId
                ?: members.firstOrNull { it.isCurrentUser }?.id
                ?: members.first().id
        )
    }
    var toMemberId by remember(selectedGroupId) {
        mutableStateOf(
            prefill?.takeIf { it.groupId == selectedGroupId }?.toMemberId
                ?: members.firstOrNull { it.id != fromMemberId }?.id
                ?: members.first().id
        )
    }
    var amountInput by remember {
        mutableStateOf(prefill?.amountPaise?.let { Formatters.paiseToInputString(it) }.orEmpty())
    }
    var method by remember { mutableStateOf(PaymentMethod.UPI) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Record Repayment", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Updates group balances immediately on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (groupSummaries.size > 1 && prefill == null) {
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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Paid by", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    members.forEach { member ->
                        FilterChip(
                            selected = fromMemberId == member.id,
                            onClick = { fromMemberId = member.id; errorMsg = null },
                            label = { Text(if (member.isCurrentUser) "You" else member.displayName.substringBefore(" ")) },
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Paid to", style = MaterialTheme.typography.labelLarge)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                members.forEach { member ->
                    FilterChip(
                        selected = toMemberId == member.id,
                        onClick = { toMemberId = member.id; errorMsg = null },
                        label = { Text(if (member.isCurrentUser) "You" else member.displayName.substringBefore(" ")) },
                    )
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it; errorMsg = null },
                label = { Text("Repayment Amount (₹)") },
                prefix = { Text("₹ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settle_amount_input"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Payment method", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = method == pm,
                            onClick = { method = pm },
                            label = { Text(pm.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("e.g., UPI reference") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            errorMsg?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val paise = Formatters.parseRupeesToPaise(amountInput) ?: 0L
                    when {
                        fromMemberId == toMemberId -> errorMsg = "Payer and recipient must be different members."
                        paise <= 0L -> errorMsg = "Enter a valid repayment amount in INR."
                        else -> {
                            onConfirm(
                                selectedGroupId,
                                fromMemberId,
                                toMemberId,
                                paise,
                                method,
                                System.currentTimeMillis(),
                                note.trim(),
                                activeSummary.group.isSampleData,
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_settle_button"),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Record Settlement")
            }
        }
    }
}
