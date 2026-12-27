package dev.nattle.waystone.core.mvi

import kotlinx.coroutines.flow.Flow

interface FlowInteractor<Request, Result> {
    fun interact(upstream: Flow<Request>): Flow<Result>
}
