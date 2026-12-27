-- Pseudoregalia 0.2.0 uses the new APWorld IDs; each cling shard grants two clings.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(ITEM_MAPPING[37][1]=='clingshard')
local cling=assert(Tracker:FindObjectForCode('clingshard'))
assert(cling.Increment==2)
assert(cling.AcquiredCount==0)
for i=0,2 do
 WaystoneDispatchItem(i,37,'Cling Shard',1)
 assert(cling.AcquiredCount==(i+1)*2)
end
WaystoneDispatchItem(2,37,'Cling Shard',1)
assert(cling.AcquiredCount==6)
WaystoneDispatchClear({})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(cling.AcquiredCount==0)
