package app.monthly.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.monthly.R
import app.monthly.app
import app.monthly.domain.Money
import app.monthly.domain.MonthSummary
import app.monthly.notify.Texts
import app.monthly.ui.MainActivity
import app.monthly.ui.QuickAddActivity
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth

private data class WidgetData(val summary: MonthSummary, val perDay: Long?, val top: List<Pair<Long, Pair<String, Long>>>)

/** Home screen widget: what's left this month, per day, the top categories and an Add button. */
class BudgetWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.app.repo
        // Watch the database while Glance keeps this widget's session open, so a spend saved
        // during the session redraws it at once. Reading once here would leave the session
        // showing old totals until it closes. The watch ends with the session: nothing polls.
        val data = combine(repo.month(YearMonth.now(repo.zone)), repo.categories) { s, cats ->
            val names = cats.associate { it.id to it.name }
            WidgetData(
                s, s.perDayPaise(LocalDate.now(repo.zone)),
                s.byCategory.take(3).map { it.id to ((names[it.id] ?: "?") to it.amountPaise) },
            )
        }
        val first = data.first()
        provideContent {
            val d by data.collectAsState(first)
            GlanceTheme { Content(d) }
        }
    }

    @Composable
    private fun Content(d: WidgetData) {
        val colors = GlanceTheme.colors
        val s = d.summary
        Column(GlanceModifier.fillMaxSize().background(colors.widgetBackground).cornerRadius(20.dp).padding(14.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                    Text(
                        if (s.isOver) "${Money.format(s.overPaise)} over" else "${Money.format(s.leftPaise)} left",
                        style = TextStyle(color = if (s.isOver) colors.error else colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        if (s.isOver) "From Emergency · ${Texts.monthName(s)}"
                        else listOfNotNull("of ${Money.format(s.budgetPaise)}", d.perDay?.let { "${Money.format(it)}/day" }).joinToString(" · "),
                        style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp),
                    )
                }
                Image(
                    provider = ImageProvider(R.drawable.ic_add_circle),
                    contentDescription = "Add spend",
                    modifier = GlanceModifier.size(44.dp).clickable(actionStartActivity<QuickAddActivity>()),
                )
            }
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = s.progress,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = if (s.isOver) colors.error else colors.primary,
                backgroundColor = colors.surfaceVariant,
            )
            Spacer(GlanceModifier.height(8.dp))
            if (d.top.isEmpty()) {
                Text("Nothing spent yet this month", style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp))
            }
            d.top.forEach { (catId, pair) ->
                Row(
                    GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clickable(actionStartActivity<QuickAddActivity>(actionParametersOf(CATEGORY_KEY to catId))),
                ) {
                    Text(pair.first, maxLines = 1, style = TextStyle(color = colors.onSurface, fontSize = 13.sp), modifier = GlanceModifier.defaultWeight())
                    Text(Money.format(pair.second), style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp))
                }
            }
        }
    }

    companion object {
        /** Passed to [QuickAddActivity] as an intent extra of the same name. */
        val CATEGORY_KEY = ActionParameters.Key<Long>(QuickAddActivity.EXTRA_CATEGORY_ID)

        suspend fun refresh(context: Context) {
            try {
                BudgetWidget().updateAll(context)
            } catch (_: Exception) {
                // No widget placed, or the host is busy; the next change tries again.
            }
        }
    }
}


class BudgetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BudgetWidget()
}
