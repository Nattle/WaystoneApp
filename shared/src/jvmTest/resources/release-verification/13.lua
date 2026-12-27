-- Celeste 2.1.2: hint naming/reset and slot status use original callbacks.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
Archipelago.Seed='verification-seed'
Archipelago.__player_games[1]='Celeste (Open World)'
Archipelago.__player_aliases[1]='Verifier'
Archipelago.CheckedLocations={}
Archipelago.MissingLocations={}
WaystoneDispatchClear({apworld_version=10100,goal_area='7a',active_traps={}})
assert(WaystoneDrainCallbackErrors()=='')
assert(Tracker:FindObjectForCode('status_bar').BadgeText:find('verification-seed',1,true))
local id,code=next(LOCATION_MAPPING)
local section=assert(Tracker:FindObjectForCode(code))
local hint={finding_player=1,receiving_player=1,location=id,item=0,found=false,status=30,item_flags=1}
WaystoneDispatchRetrieved(HINTS_ID,{hint})
assert(WaystoneDrainCallbackErrors()=='')
assert(section.Highlight==Highlight.Priority)
assert(Tracker:FindObjectForCode('hint_0').BadgeText:find('Verifier',1,true))
hint.found=true
WaystoneDispatchRetrieved(HINTS_ID,{hint})
assert(section.Highlight==Highlight.None)
WaystoneDispatchClear({apworld_version=10100,goal_area='7a',active_traps={}})
assert(WaystoneDrainCallbackErrors()=='')
assert(next(all_hints)==nil)
assert(Tracker:FindObjectForCode('hint_0').BadgeText=='No uncollected hinted locations')
