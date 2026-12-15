package com.recallai.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.recallai.app.R
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle

/**
 * Streak widget. Its colour tells the day's story at a glance:
 * orange = studied today, blue = streak still alive but not studied yet today, purple = no streak.
 * Small (2×2): flame, number, one line. Wide (4×2): plus the last 7 days as check marks.
 */
class StreakWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val info = RecallWidgets.streak(context)
        val ctx = RecallWidgets.localized(context)
        provideContent { Content(ctx, info) }
    }

    @Composable
    private fun Content(ctx: Context, info: RecallWidgets.StreakInfo) {
        val wide = LocalSize.current.width >= WIDE.width
        val state = when {
            info.studiedToday -> State.ON
            info.days > 0 -> State.RISK
            else -> State.ZERO
        }
        val title = ctx.resources.getQuantityString(R.plurals.widget_days, info.days, info.days)
        val line = ctx.getString(
            when (state) {
                State.ON -> R.string.widget_streak_on
                State.RISK -> R.string.widget_streak_risk
                State.ZERO -> R.string.widget_streak_zero
            },
        )
        val white = ColorProvider(Color.White)
        val soft = ColorProvider(Color.White.copy(alpha = 0.85f))
        Box(
            GlanceModifier.fillMaxSize().background(ImageProvider(state.bg))
                .clickable(actionStartActivity(RecallWidgets.openIntent(ctx, null)))
                .semantics { contentDescription = "$title. $line" }
                .padding(14.dp),
        ) {
            if (!wide) {
                Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.Top) {
                    Image(ImageProvider(R.drawable.ic_widget_flame), null, GlanceModifier.size(30.dp))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(info.days.toString(), style = TextStyle(color = white, fontSize = 40.sp, fontWeight = FontWeight.Bold))
                    Text(line, style = TextStyle(color = soft, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 2)
                }
            } else {
                Column(GlanceModifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Image(ImageProvider(R.drawable.ic_widget_flame), null, GlanceModifier.size(26.dp))
                        Spacer(GlanceModifier.width(6.dp))
                        Text(title, style = TextStyle(color = white, fontSize = 24.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    Text(line, style = TextStyle(color = soft, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    Spacer(GlanceModifier.defaultWeight())
                    WeekRow(ctx, info.week, state)
                }
            }
        }
    }

    @Composable
    private fun WeekRow(ctx: Context, week: List<Boolean>, state: State) {
        val today = LocalDate.now()
        val locale = ctx.resources.configuration.locales[0]
        Row(GlanceModifier.fillMaxWidth()) {
            week.forEachIndexed { i, done ->
                val day = today.minusDays((week.size - 1 - i).toLong())
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                    Text(
                        day.dayOfWeek.getDisplayName(JTextStyle.SHORT, locale).take(2),
                        style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.9f)), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Box(
                        GlanceModifier.size(26.dp).background(ImageProvider(if (done) R.drawable.widget_day_done else R.drawable.widget_day_empty)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Image(ImageProvider(state.check), null, GlanceModifier.size(16.dp))
                    }
                }
            }
        }
    }

    private enum class State(val bg: Int, val check: Int) {
        ON(R.drawable.widget_bg_on, R.drawable.ic_widget_check_on),
        RISK(R.drawable.widget_bg_risk, R.drawable.ic_widget_check_risk),
        ZERO(R.drawable.widget_bg_zero, R.drawable.ic_widget_check_zero),
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}
