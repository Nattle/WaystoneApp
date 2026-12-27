-- Toy Story 2.3.2: run the original per-coin DNF evaluator on revised combat routes.
Tracker:FindObjectForCode('set_skips').CurrentStage=0
local tested=0
local tested_by_level={}
for _,level in ipairs({5,6,7,8}) do
 for index,terms in ipairs(COIN_REQ[level][0]) do
  for _,term in ipairs(terms) do
   if #term==2 and term[1]=='double_jump' and term[2]=='laser' then
    for _,code in ipairs({'double_jump','laser','ledge_grab','spin','stomp','pole_vault','pole_climb','push','visor'}) do
     local item=Tracker:FindObjectForCode(code)
     if item then item.Active=false;item.CurrentStage=0;if item.Type=='consumable' then item.AcquiredCount=0 end end
    end
    assert(coin_reachable(level,index)==0)
    Tracker:FindObjectForCode('double_jump').Active=true
    Tracker:FindObjectForCode('laser').AcquiredCount=1
    assert(coin_reachable(level,index)==1)
    tested=tested+1
    tested_by_level[level]=(tested_by_level[level] or 0)+1
   end
  end
 end
end
assert(tested>0,'No revised coin route was exercised')
assert((tested_by_level[7] or 0)>0,'No Al’s Penthouse coin route exercised')
-- Airport: the tagged 2.3.1 -> 2.3.2 diff removes Ledge Grab from these coins
-- at hard and insane tiers. The indices are frozen from that comparison.
for _,tier in ipairs({2,3}) do
 Tracker:FindObjectForCode('set_skips').CurrentStage=tier
 for _,code in ipairs({'double_jump','stomp','ledge_grab','pole_vault','pole_climb','push','visor','spin','laser'}) do
  local item=Tracker:FindObjectForCode(code)
  if item then item.Active=false;item.CurrentStage=0;if item.Type=='consumable' then item.AcquiredCount=0 end end
 end
 Tracker:FindObjectForCode('double_jump').Active=true
 for _,index in ipairs({40,41,42,43,44,45,46,47,48,49,50,53}) do assert(coin_reachable(8,index)==0, 'missing stomp '..tier..'/'..index) end
 Tracker:FindObjectForCode('stomp').Active=true
 for _,index in ipairs({40,41,42,43,44,45,46,47,48,49,50,53}) do assert(coin_reachable(8,index)==1, 'airport '..tier..'/'..index) end
end
Tracker:FindObjectForCode('stomp').Active=false
Tracker:FindObjectForCode('set_skips').CurrentStage=0
-- Toy Barn: new hover/ledge/rope terms at hard and insane tiers, frozen from the tagged diff.
for _,tier in ipairs({2,3}) do
 Tracker:FindObjectForCode('set_skips').CurrentStage=tier
 for _,code in ipairs({'double_jump','laser','spin','stomp','pole_vault','ledge_grab','rope_sliding','gadget_als_toy_barn_hover_boots','gadget_als_toy_barn_rocket_boots','gadget_als_toy_barn_disc_launcher','visor'}) do
  local item=Tracker:FindObjectForCode(code)
  if item then item.Active=false;item.CurrentStage=0;if item.Type=='consumable' then item.AcquiredCount=0 end end
 end
 Tracker:FindObjectForCode('ledge_grab').Active=true
 Tracker:FindObjectForCode('rope_sliding').Active=true
 for _,index in ipairs({49,57,64,65,66,67,68}) do assert(coin_reachable(4,index)==0, 'missing hover '..tier..'/'..index) end
 Tracker:FindObjectForCode('gadget_als_toy_barn_hover_boots').Active=true
 for _,index in ipairs({49,57,64,65,66,67,68}) do assert(coin_reachable(4,index)==1, 'toy barn '..tier..'/'..index) end
end
Tracker:FindObjectForCode('set_skips').CurrentStage=0
