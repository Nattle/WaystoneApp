# Waystone architecture

Android, iOS and the desktop development app render the same Compose tracker.
Shared behavior lives in `shared/src/commonMain/kotlin/dev/nattle/waystone`.
Platform entry points supply file access, storage, display controls, billing and native
runtime bindings. Koin wires these services in `App.kt` and `di/AppModule.kt`.

```mermaid
flowchart TD
    A[Android] --> S[Shared Kotlin and Compose]
    I[iOS] --> S
    D[Desktop development] --> S
    S --> C[Archipelago client]
    S --> P[PackSanity loader and runtime interfaces]
    P --> L[PopTracker and Lua]
    P --> U[Universal Tracker and CPython]
```

## Tracker MVI contract

```text
UI → ViewEvent → ViewModel → ActionMapper → Action → Combiner → Interactor(s)
                                                         ↓
UI ← Compose State ← ViewState ← Reducer ← DomainState ←╯
```

The tracker lives in `feature/tracker/`. Follow a map selection through these layers.

1. Compose renders `TrackerViewState` and sends `TrackerViewEvent.MapSelected` through
   the screen's event callback. Screens receive state and callbacks as parameters.
   Local UI state covers navigation, menus, filters and gestures.
2. `TrackerViewModel` queues the event. The pure `TrackerActionMapper` converts it to
   `TrackerAction.SelectMap`. The ViewModel also batches related Archipelago packets
   and schedules background connection timeouts.
3. `TrackerCombiner` owns the current `TrackerDomainState` for each flow collection.
   It routes actions through `TrackerActionRouting`, applies results in order and
   closes the collection's Lua and Universal Tracker sessions when it ends.
   Each action has its own failure status. A connection preview can be emitted
   without replacing the accumulator.
4. `TrackerReducer` projects the state into map controls, markers, checks and other
   display data. It resolves translation resources and derives enabled states.
   Reducers are pure. They perform no I/O, launch no jobs and hold no mutable state.
5. The ViewModel exposes the result as a `StateFlow`. `TrackerApp` collects it with
   lifecycle awareness and passes the current state to `TrackerScreen`.

The ViewModel passes the preceding projection to `TrackerReducer.reduceNext`.
Only a change confined to item image bytes can reuse the previous rule and check
results. A failed reduction discards the previous domain snapshot.

## Interactors and services

Use Ktor for HTTP and WebSockets. Keep raw packets at the transport boundary.
The Archipelago protocol adapter translates between wire data and typed commands
and events. PackSanity supplies archive parsing and native runtimes.

Interactors are stateless and implement the shared contract in `core/mvi`.

```kotlin
interface FlowInteractor<Request, Result> {
    fun interact(upstream: Flow<Request>): Flow<Result>
}
```

Give each operation typed requests and results. Return recoverable failures as
results and propagate coroutine cancellation. The combiner decides how a failure
affects the current state. For example, `PackageUpdateInteractor.Result.Failed`
carries the original request so the update prompt can offer a retry. Keep user
input, credentials and packet contents out of logs.

## Host events and persistence

`TrackerEventQueue` buffers startup, lifecycle and saved-slot events until the
tracker attaches. Each event is consumed once. In the other direction the
ViewModel publishes one ordered stream of `TrackerPlatformNotification` values.

- An observation lets the host persist setup fields and return a follow-up event.
- Progress such as a selected map requires an acceptance receipt. The combiner
  issues it after applying the action. The consumer checks the session again
  before writing, since the user may have switched slots while it was queued.
- Android and iOS share `TrackerSessionController`. Each implements
  `TrackerSessionStore` with its own persistence APIs and existing storage format.

## Package and image loading

Screen coordinators bridge platform operations back to events. The combiner owns
loading state, including progress, saved-slot recovery and the requested variant.
The current variant stays visible until the replacement loads. Cancellation and
failure clear the pending request. Only a successful setup import advances the
game picker to connection setup.

`TrackerImageCoordinator` batches item reads and scopes outstanding work to the
workspace, package and variant. Map, overlay and item results re-enter the tracker
as events. The combiner owns the resulting assets.

## Testing a change

Use small fixtures to check mapping, interactor results, intermediate combiner
emissions and reducer output. Test the ViewModel through events and collected
state. Include cancellation, failure and a second session when changing lifecycle
or persistence. Use the [feature guide](docs/feature-guide.md) for platform checks
and the [contribution guide](CONTRIBUTING.md) for the standard test commands.
