-- Dawn of Sorrow 7.0: door_map is a list of server entrance/exit pairs.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
local seals={};for _,region in ipairs(REGION_TABLE) do seals[region.name]='Magic Seal 1' end
local slot={seals=seals,soul_walls={'Skeleton Soul','Zombie Soul','Axe Armor Soul','Student Witch Soul'},door_map={{'Sec00Rm15','Sec01Rm2A'}}}
WaystoneDispatchClear(slot)
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(DOOR_MAP['Sec00Rm15']=='Sec01Rm2A')
assert(Tracker:FindObjectForCode('doors').CurrentStage==1)
slot.door_map={{'Sec00Rm15','Sec01Rm04'}}
WaystoneDispatchClear(slot)
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(DOOR_MAP['Sec00Rm15']=='Sec01Rm04')
