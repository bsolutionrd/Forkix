package com.forkix.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.forkix.app.MainActivity
import com.forkix.app.data.local.ForkixDatabase
import com.forkix.app.data.local.UserPreferences
import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.engine.DeviceScannerEngine
import com.forkix.app.engine.InstalledCatalogLookup
import com.forkix.app.engine.UpdateIgnorePolicy
import kotlinx.coroutines.flow.first

class ForkixUpdatesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val count = pendingUpdateCount(context)
        provideContent {
            WidgetContent(count)
        }
    }

    private suspend fun pendingUpdateCount(context: Context): Int {
        return runCatching {
            val db = ForkixDatabase.get(context)
            val repo = CatalogRepository(context, db.dao())
            val prefs = UserPreferences(context)
            val apps = repo.observeAllApps().first()
            val installed = DeviceScannerEngine.getInstalledPackagesMap(context)
            val ids = apps.filter { app ->
                InstalledCatalogLookup.candidatePackages(app).any { it in installed }
            }.map { it.id }
            val versions = if (ids.isEmpty()) emptyMap() else repo.checkLatestVersions(ids)
            val matches = DeviceScannerEngine.matchInstalledCatalogApps(
                context = context,
                catalogApps = apps,
                latestVersions = versions,
                satisfiedUpdates = prefs.getSatisfiedUpdates(),
            )
            UpdateIgnorePolicy.filterMatches(matches, prefs.getUpdateRules())
                .count { it.hasUpdate && !it.isPendingBuild }
        }.getOrDefault(0)
    }
}

@Composable
private fun WidgetContent(count: Int) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(androidx.compose.ui.graphics.Color(0xFF0A0C0B)))
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "FORKIX",
            style = TextStyle(
                color = ColorProvider(androidx.compose.ui.graphics.Color(0xFFA3E635)),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            ),
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(
            text = if (count == 1) "1 actualización" else "$count actualizaciones",
            style = TextStyle(
                color = ColorProvider(androidx.compose.ui.graphics.Color.White),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(GlanceModifier.height(8.dp))
        Text(
            text = "Actualizar todo",
            modifier = GlanceModifier
                .background(ColorProvider(androidx.compose.ui.graphics.Color(0xFFA3E635)))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable(actionStartActivity<MainActivity>()),
            style = TextStyle(
                color = ColorProvider(androidx.compose.ui.graphics.Color(0xFF0A0C0B)),
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

class ForkixUpdatesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ForkixUpdatesWidget()
}
