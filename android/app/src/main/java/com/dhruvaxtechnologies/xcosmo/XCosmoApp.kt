package com.dhruvaxtechnologies.xcosmo

import android.app.Application
import com.dhruvaxtechnologies.xcosmo.alerts.Notifier
import com.dhruvaxtechnologies.xcosmo.alerts.Workers
import com.dhruvaxtechnologies.xcosmo.data.Billing
import com.dhruvaxtechnologies.xcosmo.data.CatalogRepo
import com.dhruvaxtechnologies.xcosmo.data.ConjunctionRepo
import com.dhruvaxtechnologies.xcosmo.data.DeepSpaceRepo
import com.dhruvaxtechnologies.xcosmo.data.FeedRepo
import com.dhruvaxtechnologies.xcosmo.data.LaunchRepo
import com.dhruvaxtechnologies.xcosmo.data.PassService
import com.dhruvaxtechnologies.xcosmo.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Process-wide singletons. */
object Graph {
    lateinit var app: XCosmoApp
    lateinit var prefs: Prefs
    lateinit var catalog: CatalogRepo
    lateinit var launches: LaunchRepo
    lateinit var deep: DeepSpaceRepo
    lateinit var feed: FeedRepo
    lateinit var watch: ConjunctionRepo
    lateinit var payload: com.dhruvaxtechnologies.xcosmo.data.PayloadRepo
    lateinit var passes: PassService
    lateinit var billing: Billing
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val isReady: Boolean get() = this::billing.isInitialized

    /** Full features: during the 10-day trial or after the one-time purchase. */
    val fullAccess: Boolean get() = billing.unlocked.value || billing.trialActive
}

class XCosmoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.app = this
        com.dhruvaxtechnologies.xcosmo.report.Reporter.init(this)
        Diagnostics.install(this)
        Diagnostics.queueOldCrash()
        Graph.prefs = Prefs(this)
        com.dhruvaxtechnologies.xcosmo.data.CustomObjects.init(this)
        Graph.catalog = CatalogRepo(this, Graph.prefs)
        Graph.launches = LaunchRepo(this)
        Graph.deep = DeepSpaceRepo(this)
        Graph.feed = FeedRepo(this)
        Graph.watch = ConjunctionRepo(this, Graph.prefs, Graph.feed)
        Graph.payload = com.dhruvaxtechnologies.xcosmo.data.PayloadRepo(this)
        Graph.passes = PassService(Graph.catalog)
        Graph.billing = Billing(this, Graph.scope)
        Notifier.createChannels(this)
        Graph.feed.loadCached()
        Graph.watch.loadCached()
        Graph.scope.launch { Graph.catalog.loadFromDisk() }
        Graph.billing.start()
        Workers.schedulePeriodic(this)
    }
}
