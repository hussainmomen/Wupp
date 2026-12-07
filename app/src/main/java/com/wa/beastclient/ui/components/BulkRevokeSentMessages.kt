package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/** Where a bulk "delete my messages" run is. */
enum class BulkRevokePhase { PREPARING, CONFIRM, RUNNING, DONE }

/** Why one message could not be deleted for everyone. */
enum class BulkRevokeReason { OFFLINE, INVALID, OTHER }

/**
 * State of the "delete all my messages in this chat" run.
 *
 * [idsToDelete] holds only the messages WhatsApp can still take back; [tooOld] counts the ones past
 * its limit, which are skipped without a request.
 */
data class BulkRevokeState(
    val chatJid: String = "",
    val phase: BulkRevokePhase = BulkRevokePhase.PREPARING,
    val totalSent: Int = 0,
    val tooOld: Int = 0,
    val idsToDelete: List<String> = emptyList(),
    val processed: Int = 0,
    val deleted: Int = 0,
    val failures: Map<BulkRevokeReason, Int> = emptyMap()
)

/**
 * Confirms, then follows, deleting every message the user sent in one chat.
 *
 * Deleting one at a time is the point: WhatsApp rate-limits revokes, so the caller walks the list
 * with a gap between messages and this dialog shows where it has got to.
 */
@Composable
fun BulkRevokeSentMessagesDialog(
    state: BulkRevokeState,
    onConfirm: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val pending = state.idsToDelete.size
    val running = state.phase == BulkRevokePhase.RUNNING

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = stringResource(
                    if (state.phase == BulkRevokePhase.DONE) R.string.bulk_revoke_done_title
                    else R.string.bulk_revoke_title
                ),
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (state.phase) {
                    BulkRevokePhase.PREPARING -> {
                        Text(stringResource(R.string.bulk_revoke_preparing), fontSize = WuppTextSize.Body)
                    }

                    BulkRevokePhase.CONFIRM -> {
                        if (state.totalSent == 0) {
                            Text(
                                stringResource(R.string.bulk_revoke_body_empty),
                                fontSize = WuppTextSize.Body
                            )
                        } else if (pending == 0) {
                            Text(
                                stringResource(R.string.bulk_revoke_body_none_eligible, state.totalSent),
                                fontSize = WuppTextSize.Body
                            )
                        } else {
                            Text(
                                text = if (state.tooOld == 0) {
                                    stringResource(
                                        R.string.bulk_revoke_body_all_fresh,
                                        state.totalSent,
                                        pending
                                    )
                                } else {
                                    stringResource(
                                        R.string.bulk_revoke_body,
                                        state.totalSent,
                                        pending,
                                        state.tooOld
                                    )
                                },
                                fontSize = WuppTextSize.Body
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.bulk_revoke_note), fontSize = WuppTextSize.Caption)
                        }
                    }

                    BulkRevokePhase.RUNNING -> {
                        Text(
                            stringResource(R.string.bulk_revoke_running, state.processed, pending),
                            fontSize = WuppTextSize.Body
                        )
                        Spacer(Modifier.height(10.dp))
                        BulkProgressBar(
                            fraction = if (pending == 0) 0f else state.processed.toFloat() / pending,
                            fill = colors.accentGreen,
                            track = colors.pillInactiveBg
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.bulk_revoke_deleted_so_far, state.deleted),
                            fontSize = WuppTextSize.Caption
                        )
                    }

                    BulkRevokePhase.DONE -> {
                        Text(
                            stringResource(R.string.bulk_revoke_done_deleted, state.deleted, pending),
                            fontSize = WuppTextSize.Body
                        )
                        if (state.tooOld > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.bulk_revoke_done_skipped, state.tooOld),
                                fontSize = WuppTextSize.Body
                            )
                        }
                        BulkRevokeReason.entries.forEach { reason ->
                            val count = state.failures[reason] ?: 0
                            if (count > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    stringResource(
                                        R.string.bulk_revoke_done_failed,
                                        count,
                                        stringResource(reasonLabel(reason))
                                    ),
                                    fontSize = WuppTextSize.Body
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                BulkRevokePhase.CONFIRM -> {
                    if (pending > 0) {
                        TextButton(onClick = onConfirm) {
                            Text(
                                stringResource(R.string.bulk_revoke_confirm, pending),
                                color = colors.antiDeleteRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.common_close), color = colors.accentGreen)
                        }
                    }
                }

                BulkRevokePhase.RUNNING -> {
                    TextButton(onClick = onStop) {
                        Text(stringResource(R.string.bulk_revoke_stop), color = colors.antiDeleteRed)
                    }
                }

                BulkRevokePhase.DONE -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_close), color = colors.accentGreen)
                    }
                }

                BulkRevokePhase.PREPARING -> Unit
            }
        },
        dismissButton = {
            if (state.phase == BulkRevokePhase.CONFIRM) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
                }
            }
        }
    )
}

private fun reasonLabel(reason: BulkRevokeReason): Int = when (reason) {
    BulkRevokeReason.OFFLINE -> R.string.bulk_revoke_reason_offline
    BulkRevokeReason.INVALID -> R.string.bulk_revoke_reason_invalid
    BulkRevokeReason.OTHER -> R.string.bulk_revoke_reason_other
}

/** A plain filled bar: lighter than a spinner on a 1 GB phone while a long run is going. */
@Composable
private fun BulkProgressBar(
    fraction: Float,
    fill: androidx.compose.ui.graphics.Color,
    track: androidx.compose.ui.graphics.Color
) {
    val safe = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(track, RoundedCornerShape(3.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(safe)
                .height(6.dp)
                .background(fill, RoundedCornerShape(3.dp))
        )
    }
}
