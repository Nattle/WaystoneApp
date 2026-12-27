-- FRLG 4.1.3: gossip requires both Fame Checker access and post-game access.
local access=REGION_DATA['Lavender Pokemon Center 1F'].locations['Lavender Pokemon Center 1F - Balding Man Info'].access
local function toggle(code,value) assert(Tracker:FindObjectForCode(code),code).Active=value end
for _,code in ipairs({'fame_checker','defeat_champion'}) do toggle(code,false) end
Tracker:FindObjectForCode('fame_checker_setting').CurrentStage=1
Tracker:FindObjectForCode('early_gossipers_setting').CurrentStage=0
-- Use the pack's actual provider predicates, without replacing them.
assert(not post_game_fame())
assert(access()==AccessibilityLevel.None)
toggle('fame_checker',true)
assert(fame())
assert(access()==AccessibilityLevel.None)
toggle('defeat_champion',true)
assert(access()==AccessibilityLevel.Normal)
toggle('defeat_champion',false)
Tracker:FindObjectForCode('early_gossipers_setting').CurrentStage=1
assert(post_game_fame())
assert(access()==AccessibilityLevel.Normal)
