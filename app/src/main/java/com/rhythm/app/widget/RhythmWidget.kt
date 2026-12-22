package com.rhythm.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rhythm.app.MainActivity
import com.rhythm.app.RhythmApp
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.Mode
import com.rhythm.core.RoomSize
import com.rhythm.core.Source
import com.rhythm.core.TodayItem
import com.rhythm.core.TodayPlan
import com.rhythm.core.todaySummary
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

private val RhythmIdKey = ActionParameters.Key<String>("rhythm_id")

private val HeaderBg = ColorProvider(day = Color(0xFFE9EFEA), night = Color(0xFF101916))
private val SurfaceBg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF15201C))
private val InkColor = ColorProvider(day = Color(0xFF131C18), night = Color(0xFFEEF3F0))
private val MutedColor = ColorProvider(day = Color(0xFF54665E), night = Color(0xFF90A198))
private val DividerColor = ColorProvider(day = Color(0xFFDCE4DF), night = Color(0xFF24332D))
private val HeaderText = ColorProvider(day = Color(0xFF1F6E4E), night = Color(0xFF56BA8C))
private val HeaderSubText = ColorProvider(day = Color(0xFF54665E), night = Color(0xFF90A198))
private val DoneBg = ColorProvider(day = Color(0xFFE2F0E9), night = Color(0xFF1C3329))
private val DoneCheck = ColorProvider(day = Color(0xFF1F6E4E), night = Color(0xFF56BA8C))
private val DriftingColor = ColorProvider(day = Color(0xFFC4432E), night = Color(0xFFE67B67))
private val SoonColor = ColorProvider(day = Color(0xFF9E6200), night = Color(0xFFE3A14B))

object RhythmWidgetUpdater {
    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val app = appContext as? RhythmApp
        if (app != null) {
            app.appScope.launch {
                runCatching { RhythmWidget().updateAll(appContext) }
            }
        }
    }

    suspend fun refreshAllNow(context: Context) {
        RhythmWidget().updateAll(context.applicationContext)
    }
}

fun widgetHeaderSummary(plan: TodayPlan): String =
    when (plan.needCount) {
        0 -> "All calm · ${plan.freshCount} fresh"
        1 -> "1 needs you · ${plan.calmCount} calm"
        else -> "${plan.needCount} need you · ${plan.calmCount} calm"
    }

fun dueTextForWidget(item: TodayItem): String {
    val due = item.dueInDays
    return when {
        item.rhythm.kind == Kind.PER_WEEK -> {
            val target = item.weekTarget ?: item.rhythm.perWeek ?: 0
            "${item.weekDoneCount}/$target wk"
        }
        due == null -> "not yet"
        due < 0 -> "${-due}d late"
        due == 0 -> "today"
        else -> "in ${due}d"
    }
}

class RhythmWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as RhythmApp
        val plans = combine(
            app.repository.rhythms,
            app.repository.logs,
            app.settingsStore.settings,
        ) { rhythms, logs, settings ->
            todaySummary(
                rhythms = rhythms,
                logs = logs,
                today = LocalDate.now().toEpochDay().toInt(),
                weekStart = resolveWeekStart(settings),
                room = RoomSize.FULL,
            )
        }
        val initial = plans.first()

        provideContent {
            // Collected inside the composition: provideGlance is not re-run while a session is alive,
            // so data read only above would leave a finished row on screen.
            val plan by plans.collectAsState(initial)
            RhythmWidgetContent(
                context = context,
                plan = plan,
            )
        }
    }
}

@Composable
private fun RhythmWidgetContent(
    context: Context,
    plan: TodayPlan,
) {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val urgentItems = plan.allActionableItems.take(3)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(SurfaceBg)
            .cornerRadius(16.dp),
    ) {
        // Matte charcoal-green / light header with crisp hairline divider.
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(HeaderBg)
                .clickable(actionStartActivity(openAppIntent))
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Rhythm",
                style = TextStyle(
                    color = HeaderText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = widgetHeaderSummary(plan),
                style = TextStyle(
                    color = HeaderSubText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DividerColor),
        ) {}

        if (urgentItems.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity(openAppIntent))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "All calm today.",
                    style = TextStyle(
                        color = MutedColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        } else {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                urgentItems.forEachIndexed { index, item ->
                    WidgetRow(
                        item = item,
                        openAppIntent = openAppIntent,
                    )
                    if (index < urgentItems.lastIndex) {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(DividerColor),
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(
    item: TodayItem,
    openAppIntent: Intent,
) {
    val dueColor = when (item.freshness) {
        Freshness.DRIFTING -> DriftingColor
        Freshness.DUE_TODAY, Freshness.DUE_SOON -> SoonColor
        else -> MutedColor
    }

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Done circle — v1 widget is Done-only (Tiny and Skip stay inside the app).
        // Wrapped in a generous transparent hit target so home-screen taps don't miss.
        Box(
            modifier = GlanceModifier
                .width(48.dp)
                .height(44.dp)
                .clickable(
                    actionRunCallback<MarkDoneAction>(
                        actionParametersOf(RhythmIdKey to item.rhythm.id),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .cornerRadius(14.dp)
                    .background(DoneBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✓",
                    style = TextStyle(
                        color = DoneCheck,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(4.dp))

        Text(
            text = item.rhythm.name,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(openAppIntent)),
            style = TextStyle(
                color = InkColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )

        Spacer(modifier = GlanceModifier.width(8.dp))

        Text(
            text = dueTextForWidget(item),
            style = TextStyle(
                color = dueColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}

class MarkDoneAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val rhythmId = parameters[RhythmIdKey]?.takeIf { it.isNotBlank() } ?: return
        val app = context.applicationContext as? RhythmApp ?: return
        val today = LocalDate.now().toEpochDay().toInt()
        // Rows only show rhythms still open today, so a second tap is a stale row, not a second log.
        if (app.repository.isLoggedOn(rhythmId, today)) {
            RhythmWidget().updateAll(context.applicationContext)
            return
        }
        app.repository.logCompletion(
            rhythmId = rhythmId,
            day = today,
            mode = Mode.FULL,
            source = Source.WIDGET,
        )
        RhythmWidget().updateAll(context.applicationContext)
    }
}
