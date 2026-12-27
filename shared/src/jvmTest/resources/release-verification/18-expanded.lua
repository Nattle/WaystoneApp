-- Dark Souls 1.3.0: new ring receipt, new shop IDs, DLC autotab.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local ring=assert(Tracker:FindObjectForCode('dmoon_seance_ring'))
assert(not ring.Active)
WaystoneDispatchItem(0,11114039,'Darkmoon Seance Ring',1)
assert(ring.Active)
local shop=assert(Tracker:FindObjectForCode(LOCATION_MAPPING[11111127][1]))
local before=shop.AvailableChestCount
WaystoneDispatchLocation(11111127,'Giant Leggings')
assert(shop.AvailableChestCount==before-1)
WaystoneDrainUiHints('')
WaystoneDispatchRetrieved(CurrentLocID,30)
local hints=WaystoneDrainUiHints('')
assert(hints:find('Oolacile Sanctuary',1,true),hints)
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not ring.Active)
-- Check the six new Giant Blacksmith entries are independent and reset together.
local entries={}
for id=11111122,11111127 do
  local obj=assert(Tracker:FindObjectForCode(LOCATION_MAPPING[id][1]))
  assert(obj.AvailableChestCount==obj.ChestCount)
  entries[id]=obj
end
for id=11111122,11111127 do
  WaystoneDispatchLocation(id,'Giant Blacksmith item')
  for other=11111122,11111127 do
    local obj=entries[other]
    assert(obj.AvailableChestCount==obj.ChestCount-(other<=id and 1 or 0), tostring(other))
  end
end
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
for id=11111122,11111127 do assert(entries[id].AvailableChestCount==entries[id].ChestCount,tostring(id)) end
-- Original boss-fog predicate independently checked against toggle state.
local fog=Tracker:FindObjectForCode('setting_fogwall_lock_boss')
local key=Tracker:FindObjectForCode('boss_fog_wall_gwyndolin')
fog.Active=false;key.Active=false;assert(canPassBossFog('boss_fog_wall_gwyndolin'))
fog.Active=true;assert(not canPassBossFog('boss_fog_wall_gwyndolin'))
key.Active=true;assert(canPassBossFog('boss_fog_wall_gwyndolin'))
-- Post-Quelaag bone: exact mapped check and option reset with synthetic slot data.
local bonePath='@Lower Blighttown/BT: Homeward Bone - Pulled Lever After Quelaag'
assert(LOCATION_MAPPING[11111128][1]==bonePath)
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1,boss_bone_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(Tracker:FindObjectForCode('setting_boss_bone_shuffle').Active)
local bone=assert(Tracker:FindObjectForCode(bonePath))
assert(bone.AvailableChestCount==bone.ChestCount)
WaystoneDispatchLocation(11111128,'Post-Quelaag Homeward Bone')
assert(bone.AvailableChestCount==bone.ChestCount-1)
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1,boss_bone_shuffle=0}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not Tracker:FindObjectForCode('setting_boss_bone_shuffle').Active)
assert(bone.AvailableChestCount==bone.ChestCount)

-- All shop mappings added between tagged v1.2.2 and v1.3.0.
local added_shops={
  {11110866,"@Firelink Shrine/Domhnall of Zena After Iron Golem: Golem Helm"},
  {11110867,"@Firelink Shrine/Domhnall of Zena After Iron Golem: Golem Armor"},
  {11110868,"@Firelink Shrine/Domhnall of Zena After Iron Golem: Golem Gauntlets"},
  {11110869,"@Firelink Shrine/Domhnall of Zena After Iron Golem: Golem Leggings"},
  {11110870,"@Firelink Shrine/Domhnall of Zena After O+S: Smough's Helm"},
  {11110871,"@Firelink Shrine/Domhnall of Zena After O+S: Smough's Armor"},
  {11110872,"@Firelink Shrine/Domhnall of Zena After O+S: Smough's Gauntlets"},
  {11110873,"@Firelink Shrine/Domhnall of Zena After O+S: Smough's Leggings"},
  {11110874,"@Firelink Shrine/Domhnall of Zena After O+S: Ornstein's Helm"},
  {11110875,"@Firelink Shrine/Domhnall of Zena After O+S: Ornstein's Armor"},
  {11110876,"@Firelink Shrine/Domhnall of Zena After O+S: Ornstein's Gauntlets"},
  {11110877,"@Firelink Shrine/Domhnall of Zena After O+S: Ornstein's Leggings"},
  {11110878,"@Firelink Shrine/Domhnall of Zena After Gwyndolin: Crown of the Dark Sun"},
  {11110879,"@Firelink Shrine/Domhnall of Zena After Gwyndolin: Moonlight Robe"},
  {11110880,"@Firelink Shrine/Domhnall of Zena After Gwyndolin: Moonlight Gloves"},
  {11110881,"@Firelink Shrine/Domhnall of Zena After Gwyndolin: Moonlight Waistcloth"},
  {11110887,"@Firelink Shrine/Domhnall of Zena Under Aqueduct After Artorias: Helm of Artorias"},
  {11110888,"@Firelink Shrine/Domhnall of Zena Under Aqueduct After Artorias: Armor of Artorias"},
  {11110889,"@Firelink Shrine/Domhnall of Zena Under Aqueduct After Artorias: Gauntlets of Artorias"},
  {11110890,"@Firelink Shrine/Domhnall of Zena Under Aqueduct After Artorias: Leggings of Artorias"},
  {11111064,"@Upper Undead Burg/Male Undead Merchant: Dagger"},
  {11111065,"@Upper Undead Burg/Male Undead Merchant: Shortsword"},
  {11111066,"@Upper Undead Burg/Male Undead Merchant: Scimitar"},
  {11111067,"@Upper Undead Burg/Male Undead Merchant: Rapier"},
  {11111068,"@Upper Undead Burg/Male Undead Merchant: Hand Axe"},
  {11111069,"@Upper Undead Burg/Male Undead Merchant: Club"},
  {11111070,"@Upper Undead Burg/Male Undead Merchant: Reinforced Club"},
  {11111071,"@Upper Undead Burg/Male Undead Merchant: Spear"},
  {11111072,"@Upper Undead Burg/Male Undead Merchant: Short Bow"},
  {11111073,"@Upper Undead Burg/Male Undead Merchant: East-West Shield"},
  {11111074,"@Upper Undead Burg/Male Undead Merchant: Small Leather Shield"},
  {11111075,"@Upper Undead Burg/Male Undead Merchant: Buckler"},
  {11111076,"@Upper Undead Burg/Male Undead Merchant: Leather Shield"},
  {11111077,"@Upper Undead Burg/Male Undead Merchant: Heater Shield"},
  {11111078,"@Upper Undead Burg/Male Undead Merchant: Warrior's Round Shield"},
  {11111079,"@Upper Undead Burg/Male Undead Merchant: Chain Helm"},
  {11111080,"@Upper Undead Burg/Male Undead Merchant: Chain Armor"},
  {11111081,"@Upper Undead Burg/Male Undead Merchant: Leather Gauntlets"},
  {11111082,"@Upper Undead Burg/Male Undead Merchant: Chain Leggings"},
  {11111099,"@Undead Parish/Andre of Astora: Longsword"},
  {11111100,"@Undead Parish/Andre of Astora: Broadsword"},
  {11111101,"@Undead Parish/Andre of Astora: Bastard Sword"},
  {11111102,"@Undead Parish/Andre of Astora: Battle Axe"},
  {11111103,"@Undead Parish/Andre of Astora: Warpick"},
  {11111104,"@Undead Parish/Andre of Astora: Caestus"},
  {11111105,"@Undead Parish/Andre of Astora: Pike"},
  {11111106,"@Undead Parish/Andre of Astora: Large Leather Shield"},
  {11111107,"@Undead Parish/Andre of Astora: Tower Kite Shield"},
  {11111108,"@Undead Parish/Andre of Astora: Caduceus Kite Shield"},
  {11111109,"@Firelink Shrine/Domhnall of Zena: Crystal Straight Sword"},
  {11111110,"@Firelink Shrine/Domhnall of Zena: Crystal Greatsword"},
  {11111111,"@Firelink Shrine/Domhnall of Zena: Crystal Shield"},
  {11111112,"@Firelink Shrine/Domhnall of Zena: Helm of the Wise"},
  {11111113,"@Firelink Shrine/Domhnall of Zena: Armor of the Glorious"},
  {11111114,"@Firelink Shrine/Domhnall of Zena: Gauntlets of the Vanquisher"},
  {11111115,"@Firelink Shrine/Domhnall of Zena: Boots of the Explorer"},
  {11111116,"@Firelink Shrine/Griggs of Vinheim: Sorcerer's Catalyst"},
  {11111117,"@Upper New Londo Ruins/Rickert of Vinheim: Sorcerer's Catalyst"},
  {11111118,"@Firelink Shrine/Petrus of Thorolund: Talisman"},
  {11111119,"@Firelink Shrine/Petrus of Thorolund: Thorolund Talisman"},
  {11111120,"@Undead Parish/Oswald of Carim: Indictment"},
  {11111121,"@Undead Parish/Oswald of Carim: Velka's Talisman"},
  {11111083,"@Sen's Fortress/Crestfallen Merchant: Greatsword"},
  {11111084,"@Sen's Fortress/Crestfallen Merchant: Greataxe"},
  {11111085,"@Sen's Fortress/Crestfallen Merchant: Balder Shield"},
  {11111086,"@Sen's Fortress/Crestfallen Merchant: Tower Shield"},
  {11111087,"@Sen's Fortress/Crestfallen Merchant: Catarina Helm"},
  {11111088,"@Sen's Fortress/Crestfallen Merchant: Catarina Armor"},
  {11111089,"@Sen's Fortress/Crestfallen Merchant: Catarina Gauntlets"},
  {11111090,"@Sen's Fortress/Crestfallen Merchant: Catarina Leggings"},
  {11111091,"@Sen's Fortress/Crestfallen Merchant: Steel Helm"},
  {11111092,"@Sen's Fortress/Crestfallen Merchant: Steel Armor"},
  {11111093,"@Sen's Fortress/Crestfallen Merchant: Steel Gauntlets"},
  {11111094,"@Sen's Fortress/Crestfallen Merchant: Steel Leggings"},
  {11111095,"@Sen's Fortress/Crestfallen Merchant: Balder Helm"},
  {11111096,"@Sen's Fortress/Crestfallen Merchant: Balder Armor"},
  {11111097,"@Sen's Fortress/Crestfallen Merchant: Balder Gauntlets"},
  {11111098,"@Sen's Fortress/Crestfallen Merchant: Balder Leggings"},
  {11111122,"@Anor Londo/Giant Blacksmith: Giant's Halberd"},
  {11111123,"@Anor Londo/Giant Blacksmith: Giant Shield"},
  {11111124,"@Anor Londo/Giant Blacksmith: Giant Helm"},
  {11111125,"@Anor Londo/Giant Blacksmith: Giant Armor"},
  {11111126,"@Anor Londo/Giant Blacksmith: Giant Gauntlets"},
  {11111127,"@Anor Londo/Giant Blacksmith: Giant Leggings"},
}
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local seen={}
for _,entry in ipairs(added_shops) do
 local id,path=entry[1],entry[2]
 assert(LOCATION_MAPPING[id][1]==path,tostring(id))
 local obj=assert(Tracker:FindObjectForCode(path),path)
 assert(not seen[obj],path); seen[obj]=true
 assert(obj.AvailableChestCount==obj.ChestCount,path)
 WaystoneDispatchLocation(id,'added shop check')
 assert(obj.AvailableChestCount==obj.ChestCount-1,path)
end
WaystoneDispatchClear({options={goal_condition='gwyn',shop_shuffle=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
for _,entry in ipairs(added_shops) do
 local obj=Tracker:FindObjectForCode(entry[2]); assert(obj.AvailableChestCount==obj.ChestCount,entry[2])
end
