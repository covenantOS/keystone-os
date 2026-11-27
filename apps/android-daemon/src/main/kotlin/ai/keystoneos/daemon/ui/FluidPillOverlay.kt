package ai.keystoneos.daemon.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class FluidPillState(
    val visible: Boolean = false,
    val agentLabel: String = "Claude Code",
    val statusText: String = "Running on Ghost Display",
    val pendingApprovalTitle: String? = null,
    val pendingApprovalDetail: String? = null
)

/**
 * ColorOS Fluid Cloud-inspired live agent pill.
 * Stays compact during background execution and expands smoothly with spring
 * physics when a policy-gated action needs 1-tap user approval.
 */
@Composable
fun FluidPillOverlay(
    state: FluidPillState,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onStopAgent: () -> Unit
) {
    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn() + expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut() + shrinkVertically()
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xEE141518),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.agentLabel,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.pendingApprovalTitle ?: state.statusText,
                            color = Color(0xFFB8BDC7),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(onClick = onStopAgent) {
                        Text("Stop", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                    }
                }

                if (state.pendingApprovalTitle != null) {
                    state.pendingApprovalDetail?.let { detail ->
                        Text(
                            text = detail,
                            color = Color(0xFFD5D9E0),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    ) {
                        OutlinedButton(onClick = onDeny) {
                            Text("Deny", color = Color.White, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF3B82F6)
                            )
                        ) {
                            Text("Approve", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
