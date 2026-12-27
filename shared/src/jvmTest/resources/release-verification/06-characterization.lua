-- Exact v0.1.1 asset characterization: this proves a failed receipt, not compatibility.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
assert(ITEM_MAPPING[262147][1]=='SpiritFlame')
local item=assert(Tracker:FindObjectForCode('spirit_flame'))
assert(Tracker:FindObjectForCode('SpiritFlame')==nil)
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
item.Active=false
WaystoneDispatchItem(0,262147,'Spirit Flame',1)
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not item.Active, 'original mapping unexpectedly activated spirit_flame')
