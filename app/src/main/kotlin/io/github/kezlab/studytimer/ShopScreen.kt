package io.github.kezlab.studytimer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ShopScreen(
    study: StudyState, app: StudyModel, wallet: Wallet, showBuddy: Boolean, onBuddy: (Boolean) -> Unit,
    onProfile: () -> Unit,
) {
    var preview by rememberSaveable { mutableStateOf<Buddy?>(null) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 540.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            item {
                PageTitle("상점", onProfile)
                WalletSummary(wallet, study.profile == null)
                if (study.offline) {
                    Hint("저장된 잔액이에요. 서버에 다시 연결하면 구매하고 선택할 수 있어요.",
                        Modifier.padding(vertical = 8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("공부 친구", Modifier.weight(1f))
                    Hint("${wallet.owned.size} / ${Buddy.entries.size} 보유")
                }
            }
            Buddy.entries.chunked(2).forEach { pair ->
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (buddy in pair) {
                            BuddyTile(buddy, wallet, Modifier.weight(1f)) { preview = buddy }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().toggleable(showBuddy, role = Role.Switch, onValueChange = onBuddy)
                    .padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("타이머에 캐릭터 표시", Modifier.weight(1f), color = colors.onSurface,
                        fontWeight = FontWeight.Medium, fontSize = 16.sp)
                    Switch(checked = showBuddy, onCheckedChange = null)
                }
                Hint(if (showBuddy) "집중할 때는 책을 읽고 휴식할 때는 함께 쉬어요."
                    else "타이머에는 책과 컵이 보여요. 친구 목록에는 선택한 캐릭터가 보여요.")
            }
        }
    }
    preview?.let { buddy ->
        PreviewBuddy(buddy, wallet, study.busy || study.offline, dismiss = { preview = null }) { buy ->
            preview = null
            app.shop(buddy, buy)
        }
    }
}

@Composable
private fun WalletSummary(wallet: Wallet, guest: Boolean) {
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp),
        color = colors.primaryContainer, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text("P", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.onPrimary)
                }
                Spacer(Modifier.width(10.dp))
                Text("${wallet.points} 포인트", color = colors.onPrimaryContainer,
                    fontWeight = FontWeight.Bold, fontSize = 23.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("집중 1분마다 1P · 다음 1P까지 ${60 - wallet.earnedSeconds % 60}초",
                fontSize = 15.sp, color = colors.onPrimaryContainer)
            Spacer(Modifier.height(3.dp))
            Text(if (guest) "게스트 포인트와 캐릭터는 이 기기에 남아요." else "서버에 저장된 집중 시간으로 적립해요.",
                color = colors.onPrimaryContainer, fontSize = 14.sp)
        }
    }
}

@Composable
private fun BuddyTile(buddy: Buddy, wallet: Wallet, modifier: Modifier, preview: () -> Unit) {
    val chosen = wallet.equipped == buddy.id
    val owned = buddy.id in wallet.owned
    Surface(onClick = preview, modifier = modifier, shape = RoundedCornerShape(20.dp),
        color = colors.surface, border = BorderStroke(if (chosen) 2.dp else 1.dp,
            if (chosen) colors.primary else colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(94.dp).background(buddy.accent.copy(alpha = .12f), CircleShape),
                contentAlignment = Alignment.Center) {
                Portrait(buddy, if (chosen) Pose.Read else Pose.Ready, Modifier.size(86.dp))
            }
            Spacer(Modifier.height(7.dp))
            Text(buddy.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            Text(when {
                chosen -> "함께하는 중"
                owned -> "보유 중"
                else -> "${buddy.price}P"
            }, color = if (chosen || !owned) colors.primary else colors.onSurfaceVariant,
                fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PreviewBuddy(
    buddy: Buddy, wallet: Wallet, blocked: Boolean, dismiss: () -> Unit, change: (Boolean) -> Unit,
) {
    val owned = buddy.id in wallet.owned
    val equipped = wallet.equipped == buddy.id
    val missing = buddy.price - wallet.points
    var rest by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text("${buddy.species} ${buddy.title}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Portrait(buddy, if (rest) Pose.Rest else Pose.Read, Modifier.size(145.dp), describe = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !rest, onClick = { rest = false }, label = { Text("집중할 때") })
                    FilterChip(selected = rest, onClick = { rest = true }, label = { Text("쉴 때") })
                }
                Spacer(Modifier.height(8.dp))
                Hint(when {
                    equipped -> "지금 함께 공부하는 친구예요."
                    owned -> "타이머와 친구 목록에 표시할 수 있어요."
                    missing > 0 -> "${missing}P가 더 필요해요.\n남은 집중 시간 ${durationText((missing * 60 - wallet.earnedSeconds % 60).toInt())}"
                    else -> "${buddy.price}P를 사용하면 ${wallet.points - buddy.price}P가 남아요. 구매할까요?"
                })
            }
        },
        confirmButton = {
            if (!equipped && (owned || missing <= 0)) {
                Button(onClick = { change(!owned) }, enabled = !blocked) {
                    Text(if (owned) "함께 공부하기" else "${buddy.price}P로 구매")
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("닫기") } })
}
