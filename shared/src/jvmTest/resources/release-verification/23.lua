-- FFX 0.9.0: nested receipt mapping and changed authored capture/sphere rules.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local item=assert(Tracker:FindObjectForCode('rustysword'))
item.Active=false
WaystoneDispatchItem(0,40993,'Rusty Sword',1)
assert(item.Active)
local file=assert(io.open('locations/regions/Omega Ruins.json'));local source=file:read('*all');file:close()
assert(source:find('@Monster Arena/Fiend Capture, @Inside Sin',1,true))
file=assert(io.open("locations/generic/Jecht's Spheres.json"));source=file:read('*all');file:close()
assert(source:find('@S.S. Liki/Encounter Sin Fin (Event)',1,true))
