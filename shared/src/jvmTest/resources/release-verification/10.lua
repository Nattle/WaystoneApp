-- Ys VIII 2.3: nested item mappings and entrance-check failsafe.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({options={dungeon_entrance_shuffle=1},dungeon_entrances={['OO TGT Exit']='Temple of the Great Tree Garden'}})
assert(WaystoneDrainCallbackErrors()=='')
assert(SLOT_DATA.options.dungeon_entrance_shuffle==1, 'clear must complete, not swallow an error')
assert(Tracker:FindObjectForCode('DungeonRandomized').Active)
local grip=assert(Tracker:FindObjectForCode('Grip_Gloves'))
assert(not grip.Active)
WaystoneDispatchItem(0,73700,'Grip Gloves',1)
assert(grip.Active)
assert(DungeonEntrancesFailsafe('mp6301','mp6409'))
DungeonEntrances['OO TGT Exit']='Other destination'
assert(not DungeonEntrancesFailsafe('mp6301','mp6409'))
WaystoneDispatchClear({options={dungeon_entrance_shuffle=0}})
assert(not grip.Active)
assert(not Tracker:FindObjectForCode('DungeonRandomized').Active)
assert(WaystoneDrainCallbackErrors()=='')
