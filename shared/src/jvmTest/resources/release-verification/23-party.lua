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

-- Party and ranged negative controls
for _,n in ipairs({'tidus','rikku','wakka','lulu','yuna','kimahri','auron','seymour'}) do Tracker:FindObjectForCode('partymember:'..n).Active=false end; Tracker:FindObjectForCode('partymember:tidus').Active=true; Tracker:FindObjectForCode('partymember:rikku').Active=true; assert(hasSwimmers(2) and not hasMinimumParty(3) and not hasRanged())

-- Lulu supplies ranged third party member
Tracker:FindObjectForCode('partymember:lulu').Active=true; assert(hasSwimmers(2) and hasMinimumParty(3) and hasRanged())

-- Missing swimmer denies requirement
Tracker:FindObjectForCode('partymember:rikku').Active=false; Tracker:FindObjectForCode('partymember:auron').Active=true; assert(not hasSwimmers(2) and hasMinimumParty(3) and hasRanged())
