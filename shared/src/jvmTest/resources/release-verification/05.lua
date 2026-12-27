local data={['Hexagon Quest Prayer']=0,hexagon_quest_ability_type=1,ability_shuffling=1,sword_progression=1,start_with_sword=0,hexagon_quest=0,entrance_rando=0,ice_grappling=0,ladder_storage=0,shuffle_enemy_drops=2,shuffle_enemy_souls=1,combat_logic=2}
Archipelago.PlayerNumber=1
WaystoneDispatchClear(data)
assert(WaystoneDrainCallbackErrors()=='')
assert(combat_logic_mode()==2)
assert(Tracker:FindObjectForCode('enemy_drop_shuffle_setting').CurrentStage==2)
local index=0; local count=0
for soul,code in pairs(ENEMY_SOUL_CODES) do
 assert(not enemy_soul_access(soul),soul)
 local key,entry
 for k,v in pairs(ENEMY_SOUL_ITEM_MAPPING) do if v[1]==code then key=k; entry=v; break end end
 assert(entry,code)
 WaystoneDispatchItem(index,type(key)=='number' and key or -1,type(key)=='string' and key or '',1)
 assert(enemy_soul_access(soul),soul)
 index=index+1; count=count+1
end
assert(count==32,'actual souls '..count)
local name='Overworld - [Central] Blob Near Ruined Passage Door'
local section=assert(Tracker:FindObjectForCode(ENEMY_LOCATION_MAPPING[name][1]))
local before=section.AvailableChestCount
WaystoneDispatchLocation(999999,name)
assert(section.AvailableChestCount==before-1)
Tracker:FindObjectForCode('combat_logic_setting').CurrentStage=0
assert(combat_logic_on('overworld'))
Tracker:FindObjectForCode('combat_logic_setting').CurrentStage=2
assert(not combat_logic_on('overworld'))
WaystoneDispatchClear(data)
assert(section.AvailableChestCount==section.ChestCount)
for soul in pairs(ENEMY_SOUL_CODES) do assert(not enemy_soul_access(soul)) end
