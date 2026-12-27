-- Synthetic full-size topology derived from the release's vanilla door table;
-- this is not an APWorld seed and does not establish shuffled reachability.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
local vanilla={}
for entrance,exit in pairs(DOOR_MAP) do vanilla[entrance]=exit end
local function as_pairs(map)
  local out={}
  for entrance,exit in pairs(map) do table.insert(out,{entrance,exit}) end
  return out
end
local function check(map)
  local n=0
  for entrance,exit in pairs(map) do
    assert(DOOR_MAP[entrance]==exit, entrance)
    n=n+1
  end
  local actual=0
  for _ in pairs(DOOR_MAP) do actual=actual+1 end
  assert(n==40 and actual==n)
end
local seals={}
for _,region in ipairs(REGION_TABLE) do seals[region.name]='Magic Seal 1' end
local slot={seals=seals,soul_walls={'Skeleton Soul','Zombie Soul','Axe Armor Soul','Student Witch Soul'},door_map=as_pairs(vanilla)}
local function clear()
  WaystoneDispatchClear(slot)
  local errors=WaystoneDrainCallbackErrors(); assert(errors=='',errors)
end
clear(); check(vanilla)
local shuffled={}
for entrance,exit in pairs(vanilla) do shuffled[entrance]=exit end
local a,b,c,d='Sec00Rm15','Sec02Rm07','Sec00Rm16','Sec01Rm2A'
assert(vanilla[a]==b and vanilla[c]==d)
shuffled[a]=d; shuffled[d]=a; shuffled[c]=b; shuffled[b]=c
slot.door_map=as_pairs(shuffled)
clear(); check(shuffled)
clear(); check(shuffled)
slot.door_map=as_pairs(vanilla)
clear(); check(vanilla)
