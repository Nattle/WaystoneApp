package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class FakeArchipelagoRepositoryTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun emitsLifecycleAndRemoteEvents() = runTest {
        val repository = FakeArchipelagoRepository()
        val events = mutableListOf<ArchipelagoEvent>()
        val collection = launch { repository.events().take(4).toList(events) }
        runCurrent()

        repository.connect(
            ArchipelagoConnectRequest(
                "ws://localhost:38281",
                "Player1",
                null,
                "Tunic",
                setOf("Tracker"),
            )
        )
        repository.emit(
            ArchipelagoEvent.ItemReceived(index = 0, itemId = 1, itemName = "Sword", player = 2)
        )
        repository.disconnect()
        collection.join()

        assertIs<ArchipelagoEvent.Connecting>(events[0])
        assertIs<ArchipelagoEvent.Connected>(events[1])
        assertEquals("Sword", assertIs<ArchipelagoEvent.ItemReceived>(events[2]).itemName)
        assertIs<ArchipelagoEvent.Disconnected>(events[3])
    }

    @Test
    fun recordsSentCommands() = runTest {
        val repository = FakeArchipelagoRepository()
        val command = ArchipelagoCommand.SetNotify(setOf("slot:item"))

        repository.send(command).getOrThrow()

        assertEquals(listOf<ArchipelagoCommand>(command), repository.sentCommands)
    }
}
