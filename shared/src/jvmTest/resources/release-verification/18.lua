-- Dark Souls 1.3.0: new ring receipt, new shop IDs, DLC autotab.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local ring=assert(Tracker:FindObjectForCode('dmoon_seance_ring'))
assert(not ring.Active)
WaystoneDispatchItem(0,11114039,'Darkmoon Seance Ring',1)
assert(ring.Active)
local shop=assert(Tracker:FindObjectForCode(LOCATION_MAPPING[11111127][1]))
local before=shop.AvailableChestCount
WaystoneDispatchLocation(11111127,'Giant Leggings')
assert(shop.AvailableChestCount==before-1)
WaystoneDrainUiHints('')
WaystoneDispatchRetrieved(CurrentLocID,30)
local hints=WaystoneDrainUiHints('')
assert(hints:find('Oolacile Sanctuary',1,true),hints)
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not ring.Active)
