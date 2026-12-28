package dev.nattle.waystone.core.ui

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

sealed interface UiText {
    data class Raw(val value: String) : UiText

    data class Resource(val res: StringResource, val args: List<Any> = emptyList()) : UiText

    @Composable
    fun asString(): String =
        when (this) {
            is Raw -> value
            is Resource ->
                stringResource(
                    res,
                    *args.map { if (it is UiText) it.asString() else it }.toTypedArray(),
                )
        }

    fun debugString(): String =
        when (this) {
            is Raw -> value
            is Resource -> "Resource(${res.key}, args=$args)"
        }
}

fun String.asUiText(): UiText = UiText.Raw(this)

fun StringResource.asUiText(vararg args: Any): UiText = UiText.Resource(this, args.toList())
