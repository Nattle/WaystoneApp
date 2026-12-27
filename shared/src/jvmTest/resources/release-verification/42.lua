-- Minish Cap .50 AP variant: old-world spin mapping is pack-owned.
assert(type(ITEM_MAPPING_OLD)=='table')
assert(type(ITEM_MAPPING_OLD['0.2.0'])=='table')
local id,entry
for k,v in pairs(ITEM_MAPPING_OLD['0.2.0']) do
 for _,tuple in ipairs(v) do if tuple[2]=='spin_0.2.0' then id=k;entry=tuple end end
end
assert(id and entry)
resetItem(entry[1],entry[2])
assert(spin_setting_count==0)
incrementItem(entry[1],entry[2])
assert(Tracker:FindObjectForCode('spinattack').Active)
assert(spin_setting_count==1)
