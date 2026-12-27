local fences=assert(Tracker:FindObjectForCode('coloredFences'))
local feather=assert(Tracker:FindObjectForCode('addFeather'))
fences.CurrentStage=1
feather.CurrentStage=1
Tracker:FindObjectForCode('item_feather').Active=false
for _,c in ipairs({'switch_blue','switch_red','switch_green','switch_yellow'}) do Tracker:FindObjectForCode(c).Active=false end
assert(getFenceScore()==0)
Tracker:FindObjectForCode('item_feather').Active=true
assert(getFenceScore()==2)
local scores={5,6,7,8}
for i,c in ipairs({'switch_blue','switch_red','switch_green','switch_yellow'}) do
 Tracker:FindObjectForCode(c).Active=true
 assert(getFenceScore()==scores[i])
end
feather.CurrentStage=0
assert(getFenceScore()==8)
fences.CurrentStage=0
assert(getFenceScore()==8)
