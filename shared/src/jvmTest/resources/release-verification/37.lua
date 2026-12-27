-- KH1 1.5.2: stacking Wonderland, not Deep Jungle, grants the footprint route.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({world_version={1,2,0}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(beta_version_at_least_1_2_0())
Tracker:FindObjectForCode('stacking_world_items').CurrentStage=1
Tracker:FindObjectForCode('wonderland').AcquiredCount=0
Tracker:FindObjectForCode('deep_jungle').AcquiredCount=2
Tracker:FindObjectForCode('evidence').AcquiredCount=0
Tracker:FindObjectForCode('footprints').Active=false
assert(not wl_after_footprints())
Tracker:FindObjectForCode('wonderland').AcquiredCount=2
assert(wl_after_footprints())
Tracker:FindObjectForCode('wonderland').AcquiredCount=1
assert(not wl_after_footprints())
WaystoneDispatchClear({world_version={1,1,0}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not beta_version_at_least_1_2_0())
