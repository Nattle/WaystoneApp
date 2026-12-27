package dev.nattle.waystone.core.mvi

fun interface Reducer<DomainState, ViewState> {
    fun reduce(domainState: DomainState): ViewState
}
