-- Lunacid canopy: original reachability graph and corrected rule declarations.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors()
assert(errors=='',errors)
for _,name in ipairs({'Branch Lower Edge','Branch Cave','Chest','Wooden Statue (Josiah)','Wooden Statue (Sitting)'}) do
 assert(LOCATION_RULES[name]==R_FOREST_CANOPY, name)
 assert(CanReach(name)==CanEnter('Forest Canopy'),name)
end
local file=assert(io.open('locations/Forest Canopy.json'))
local source=file:read('*all')
for _,name in ipairs({'Branch Lower Edge','Branch Cave','Chest','Wooden Statue (Josiah)','Wooden Statue (Sitting)'}) do
 assert(source:find('^$CanReach|'..name,1,true), name)
end
file:close()

local starting=assert(Tracker:FindObjectForCode('starting_area'))
starting.AcquiredCount=2 -- Yosei Forest, as declared in the original graph.
Tracker:FindObjectForCode('livinggate_forest').Active=true
Tracker:FindObjectForCode('door_lock_toggle').Active=true
Tracker:FindObjectForCode('treetopdoorkey').Active=false
ClearRegionCache()
assert(CanEnter('Forest Canopy')==AccessibilityLevel.None)
Tracker:FindObjectForCode('treetopdoorkey').Active=true
ClearRegionCache()
assert(CanEnter('Forest Canopy')==AccessibilityLevel.Normal)
for _,name in ipairs({'Branch Lower Edge','Branch Cave','Chest','Wooden Statue (Josiah)','Wooden Statue (Sitting)'}) do
 assert(CanReach(name)==AccessibilityLevel.Normal,name)
end
