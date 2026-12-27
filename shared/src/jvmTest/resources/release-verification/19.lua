local item=assert(Tracker:FindObjectForCode('adeleine'))
item.Active=false
assert(not hasAdeleine())
item.Active=true
assert(hasAdeleine())
local file=assert(io.open('locations/locations.json','r'))
local source=file:read('*all')
assert(source:find('"Aqua Star 1 %- Adeleine Gift","access_rules": %["@canReachAquaStar1, %$hasAdeleine"%]'))
