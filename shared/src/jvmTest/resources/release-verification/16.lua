local item=assert(Tracker:FindObjectForCode('enguarde'))
item.Active=false
assert(not HasEnguarde())
item.Active=true
assert(HasEnguarde())
item.Active=false
local winky=assert(Tracker:FindObjectForCode('winky'))
winky.Active=true
assert(not HasEnguarde())
