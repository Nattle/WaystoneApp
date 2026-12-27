package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm

abstract class TrackerReducerTestFixture {
    protected val reducer = TrackerReducer()

    protected fun rule(code: String, directAccessibility: Boolean = false): List<RuleExpression> =
        listOf(
            RuleExpression.And(listOf(RuleTerm(code, directAccessibility = directAccessibility)))
        )
}
