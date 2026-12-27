-- Rabbit and Steel 0.3.2.2: reconnect must clear prior class/kingdom options.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
local classes={'Ancient','Assassin','Bruiser','Dancer','Defender','Druid','Heavyblade','Sniper','Spellsword','Wizard','Hammermaid','Pyromancer','Grenadier','Shadow'}
local regions={"King's Arsenal","Scholar's Nest",'Red Darkhouse','Emerald Lakeside','Churchmouse Streets','The Pale Keep','Moonlit Pinnacle','Darkhouse Depths','Atelier Aurum','Subterra Sanctum','Looping Hallway','Reflecting Pool'}
local codes={'KA','SN','RD','EL','CS','PK','MP','DD','AA','SS','LH','RP'}
local order={};for i,name in ipairs(regions) do order[name]=i end
local slot={kingdom_order=order,max_kingdoms_per_run=4,checks_per_class=classes,excluded_kingdoms=regions,shira_defeats=2,witch_defeats=3}
WaystoneDispatchClear(slot)
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
for _,name in ipairs(classes) do assert(Tracker:FindObjectForCode(name:lower()..'_checks').Active,name) end
for _,code in ipairs(codes) do assert(Tracker:FindObjectForCode(code..'_excluded').Active,code) end
slot.checks_per_class={'Wizard'};slot.excluded_kingdoms={"King's Arsenal"}
WaystoneDispatchClear(slot)
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
for _,name in ipairs(classes) do assert(Tracker:FindObjectForCode(name:lower()..'_checks').Active==(name=='Wizard'),name) end
for _,code in ipairs(codes) do assert(Tracker:FindObjectForCode(code..'_excluded').Active==(code=='KA'),code) end
