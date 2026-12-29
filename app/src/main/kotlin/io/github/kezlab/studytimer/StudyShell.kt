package io.github.kezlab.studytimer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

enum class Page(val label: String, val icon: Int) {
    Timer("타이머", R.drawable.ic_timer),
    Plan("계획", R.drawable.ic_plan),
    History("기록", R.drawable.ic_calendar),
    Friends("친구", R.drawable.ic_people),
    Shop("상점", R.drawable.ic_shop),
}

@Composable
fun StudyShell(
    pageState: MutableState<Page>, study: StudyState, app: StudyModel, timer: TimerState, remaining: Long, sync: SyncState,
    days: Map<LocalDate, StudyDay>, today: LocalDate, wallet: Wallet, sound: Boolean, onSound: () -> Unit,
    showBuddy: Boolean, onBuddy: (Boolean) -> Unit, showRecompBadges: Boolean = false,
) {
    var page by pageState
    var profile by rememberSaveable { mutableStateOf(false) }
    val model = study.timer
    val openProfile = { app.dismissMessage(); profile = true }
    val closeProfile = { app.dismissMessage(); profile = false }
    val host = remember { SnackbarHostState() }
    BackHandler(profile || page != Page.Timer) {
        if (profile) { if (!study.busy) closeProfile() } else page = Page.Timer
    }
    LaunchedEffect(study.message, profile) {
        if (!profile) study.message?.let {
            host.showSnackbar(it, duration = SnackbarDuration.Short)
            app.dismissMessage()
        }
    }
    LaunchedEffect(page) {
        if (page != Page.Timer && page != Page.Plan) app.refresh(history = page == Page.History)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        val rail = maxWidth >= 600.dp && maxHeight < 540.dp
        val content: @Composable BoxScope.() -> Unit = {
            when {
                profile -> AccountScreen(study, app, closeProfile)
                page == Page.Timer -> TimerScreen(
                    timer, remaining, days[today] ?: StudyDay(), sync,
                    if (showBuddy) Buddy.named(wallet.equipped) else null,
                    openProfile, { page = Page.History }, sound, onSound, model::configure,
                    model::start, model::pause, model::reset,
                )
                page == Page.Plan -> PlanScreen(
                    timer = timer,
                    todaySummary = days[today] ?: StudyDay(),
                    onProfile = openProfile,
                    onConfigure = model::configure,
                    onStart = model::start,
                    onPause = model::pause,
                    onReset = model::reset,
                    showRecompBadges = showRecompBadges,
                )
                page == Page.History -> HistoryScreen(days, today, sync, model::retry, openProfile)
                page == Page.Friends -> FriendsScreen(study, app, sync, openProfile)
                else -> ShopScreen(study, app, wallet, showBuddy, onBuddy, openProfile)
            }
            SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
        }
        val select: (Page) -> Unit = { page = it }
        if (rail) {
            Row(Modifier.fillMaxSize()) {
                if (!profile) {
                    Column(Modifier.fillMaxHeight().width(82.dp).background(colors.surface)
                        .selectableGroup(), verticalArrangement = Arrangement.SpaceEvenly) {
                        Page.entries.forEach { NavItem(it, page, select, Modifier.weight(1f).fillMaxWidth()) }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight(), content = content)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth(), content = content)
                if (!profile) {
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().background(colors.surface).selectableGroup()) {
                        Page.entries.forEach { NavItem(it, page, select, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(page: Page, current: Page, select: (Page) -> Unit, modifier: Modifier) {
    val chosen = page == current
    val tone = if (chosen) colors.primary else colors.onSurfaceVariant
    Column(
        modifier.selectable(chosen, role = Role.Tab, onClick = { select(page) })
            .heightIn(min = 64.dp).padding(vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp, 29.dp)
            .background(if (chosen) colors.primaryContainer else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(page.icon), null, Modifier.size(23.dp), tint = tone)
        }
        Text(page.label, fontSize = 13.sp, lineHeight = 19.sp, color = tone, maxLines = 1,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun ProfileButton(action: () -> Unit) {
    IconButton(onClick = action) {
        Icon(painterResource(R.drawable.ic_account), "내 계정", tint = colors.onSurfaceVariant)
    }
}

@Composable
fun PageTitle(title: String, onProfile: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = colors.onSurface, fontSize = 23.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
        extra()
        ProfileButton(onProfile)
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp,
        style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = colors.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Bold)
}
