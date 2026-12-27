package dev.nattle.waystone.feature.tracker.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Imports, downloads and slot restores share one cancellable job on the host's UI dispatcher. */
class PackageLoadJob(private val scope: CoroutineScope) {
    private var active: Job? = null

    fun start(load: suspend () -> Unit) {
        cancel()
        // Register before starting, since an immediate dispatcher can finish inline.
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    load()
                } finally {
                    if (active === coroutineContext[Job]) active = null
                }
            }
        active = job
        job.start()
    }

    fun cancel() {
        active?.cancel()
        active = null
    }
}
