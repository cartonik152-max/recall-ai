package com.recallai.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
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
import androidx.glance.layout.fillMaxHeight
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

/** Dark "what are we studying?" widget with three chunky keys that open a tool straight away. */
class QuickStartWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val info = RecallWidgets.streak(context)
        val ctx = RecallWidgets.localized(context)
        provideContent { Content(ctx, info) }
    }

    @Composable
    private fun Content(ctx: Context, info: RecallWidgets.StreakInfo) {
        Column(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg_ink)).padding(14.dp)) {
            Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity(RecallWidgets.openIntent(ctx, null))), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(
                    ctx.getString(R.string.widget_quick_title), modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1,
                )
                if (info.days > 0) {
                    Image(ImageProvider(R.drawable.ic_widget_flame_amber), null, GlanceModifier.size(16.dp))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(info.days.toString(), style = TextStyle(color = ColorProvider(Color(0xFFE7A33E)), fontSize = 15.sp, fontWeight = FontWeight.Bold))
                }
            }
            Spacer(GlanceModifier.height(10.dp))
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                Key(ctx, "quiz", R.string.widget_quiz, R.drawable.ic_widget_quiz, R.drawable.widget_key_green)
                Spacer(GlanceModifier.width(8.dp))
                Key(ctx, "cards", R.string.widget_cards, R.drawable.ic_widget_cards, R.drawable.widget_key_teal)
                Spacer(GlanceModifier.width(8.dp))
                Key(ctx, "panic", R.string.widget_panic, R.drawable.ic_widget_panic, R.drawable.widget_key_amber)
            }
        }
    }

    @Composable
    private fun androidx.glance.layout.RowScope.Key(ctx: Context, target: String, label: Int, icon: Int, bg: Int) {
        val text = ctx.getString(label)
        Box(
            GlanceModifier.defaultWeight().fillMaxHeight().background(ImageProvider(bg))
                .clickable(actionStartActivity(RecallWidgets.openIntent(ctx, target)))
                .semantics { contentDescription = text }
                .padding(bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally, verticalAlignment = Alignment.Vertical.CenterVertically) {
                Image(ImageProvider(icon), null, GlanceModifier.size(22.dp))
                Spacer(GlanceModifier.height(4.dp))
                Text(text.uppercase(), style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 1)
            }
        }
    }
}

class QuickStartWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickStartWidget()
}
