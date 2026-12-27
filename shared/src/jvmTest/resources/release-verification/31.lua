-- Platinum 2.2.1: release changes are desktop spacing; inspect the original assets.
for _,path in ipairs({'layouts/inlogic/inlogic_new.json','layouts/inlogic/inlogic_split.json'}) do
 local file=assert(io.open(path));local source=file:read('*all');file:close()
 assert(source:find('5,5,-300,-380',1,true))
 assert(source:find('170,34',1,true))
end
assert(Tracker:FindObjectForCode('inlogic_1'))
