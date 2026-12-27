-- RaC3 1.6.9: server-shaped weapon-level and Vidcomic health options.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
local slot={Shortcuts={},['One HP Challenge']={},['VidComic Health Upgrade Locations']=1,['Weapon Level Locations']={'V2','V4','V8'}}
WaystoneDispatchClear(slot)
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(Tracker:FindObjectForCode('VCHealth').CurrentStage==1)
for _,v in ipairs({2,4,8}) do assert(Tracker:FindObjectForCode('WepV'..v).CurrentStage==1) end
local section=assert(Tracker:FindObjectForCode(LOCATION_MAPPING[51000680][1][1]))
local before=section.AvailableChestCount
WaystoneDispatchLocation(51000680,'Qwark Vidcomic 1 Health Upgrade')
assert(section.AvailableChestCount==before-1)
