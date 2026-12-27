package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand

internal suspend fun TrackerDomainState.sendTextCommand(
    operationContext: TrackerDependencies,
    rawText: String,
): TrackerDomainState {
    val text = rawText.trim()
    if (text.isEmpty()) return this
    if (connectionStatus != TrackerConnectionStatus.Connected) {
        return copy(visibleError = "Connect to Archipelago before sending a command.")
    }
    if (isGoogleApprovalTestSession) {
        return appendTextMessage(TrackerTextMessage(text = text, isOutgoing = true))
            .appendTextMessage(
                TrackerTextMessage(text = GOOGLE_APPROVAL_TEST_MESSAGE, isOutgoing = false)
            )
    }
    return operationContext.archipelagoInteractor
        .send(ArchipelagoCommand.Say(text))
        .fold(
            onSuccess = {
                appendTextMessage(TrackerTextMessage(text = text, isOutgoing = true))
            },
            onFailure = { error ->
                copy(visibleError = error.message ?: "Could not send Archipelago command.")
            },
        )
}

internal fun TrackerDomainState.appendTextMessage(message: TrackerTextMessage): TrackerDomainState =
    copy(textMessages = (textMessages + message).takeLast(TEXT_MESSAGE_HISTORY_SIZE))

private const val TEXT_MESSAGE_HISTORY_SIZE = 100
