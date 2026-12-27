Archipelago.PlayerNumber=1
WaystoneDispatchClear({})
assert(WaystoneDrainCallbackErrors()=='')
for _,c in ipairs({'WizardMonkey','SuperMonkey','NinjaMonkey','Alchemist','Druid','Mermonkey','Skywarden'}) do Tracker:FindObjectForCode(c..'-TUnlock').Active=false end
assert(magiconly()==0)
WaystoneDispatchItem(0,115,'Skywarden',1)
assert(Tracker:FindObjectForCode('Skywarden-TUnlock').Active)
assert(magiconly()==1)
WaystoneDispatchItem(1,133,'Dan D Monkey',1)
assert(Tracker:FindObjectForCode('DanDMonkey-HUnlock').Active)
WaystoneDispatchClear({})
assert(not Tracker:FindObjectForCode('Skywarden-TUnlock').Active)
