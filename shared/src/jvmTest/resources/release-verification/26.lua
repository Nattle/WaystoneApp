-- Golden Sun TLA 0.3.3: preserve the corrected authored conjunctions.
local file=assert(io.open('locations/Overworld/locations.jsonc'));local source=file:read('*all');file:close()
local compact=source:gsub('%s','')
assert(compact:find('"name":"BreakingBridgesRoom","short_name":"Bridges","access_rules":["frost"]',1,true))
local _,count=source:gsub('magma_rock_shortcut,burst','')
assert(count==6) -- four existing routes plus the two corrected djinn routes.
local shortcut=assert(Tracker:FindObjectForCode('magma_rock_shortcut'))
local burst=assert(Tracker:FindObjectForCode('burst'))
shortcut.Active=true
burst.Active=false
assert(has('magma_rock_shortcut') and not has('burst'))
burst.Active=true
assert(has('magma_rock_shortcut') and has('burst'))
