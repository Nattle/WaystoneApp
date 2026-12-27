package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlinx.coroutines.CoroutineDispatcher

internal data class TrackerDependencies(
    val logger: PopLogger,
    val archipelagoInteractor: ArchipelagoInteractor,
    val packageUpdateInteractor: PackageUpdateInteractor,
    val runtimeDiagnostics: TrackerRuntimeDiagnostics,
    val googleApprovalTestPackageProvider: suspend () -> ImportedTrackerPackage,
    val luaDispatcher: CoroutineDispatcher,
    val universalTrackerDispatcher: CoroutineDispatcher,
    val ruleEvaluator: RuleEvaluator,
    val onRuntimeFailure: () -> Unit = {},
)
