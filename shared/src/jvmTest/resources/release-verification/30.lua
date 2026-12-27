-- FFXII 0.3.5: aeropass graph instead of the removed skyferry functions.
local function set(code,value) local o=assert(Tracker:FindObjectForCode(code),code); if o.Type=='consumable' then o.AcquiredCount=value else o.Active=value>0 end end
for _,code in ipairs({'rab_aero','nal_aero','bhu_aero','arc_aero','bal_aero','access_key','basch','goddess_magicite'}) do set(code,0) end
assert(not aero('bhu_aero'))
assert(not leviathan())
set('bhu_aero',1)
assert(not aero('bhu_aero'))
set('rab_aero',1)
assert(aero('bhu_aero'))
assert(not leviathan())
set('basch',1)
assert(leviathan())
set('rab_aero',0)
assert(not leviathan())
set('access_key',1)
assert(aero('bhu_aero'))
assert(leviathan())
assert(not aeroNoStrahl('bhu_aero'))
