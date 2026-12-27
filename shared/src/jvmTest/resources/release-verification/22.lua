-- Clair Obscur 0.4.3: renamed mapped check and corrected Free Aim requirement.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({options={shuffle_free_aim=1}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local code='@Entrance - Flying Manor/Lampmaster Wing - Rope behind single Steel Chevaliere'
assert(LOCATION_MAPPING[333371][1]==code)
local section=assert(Tracker:FindObjectForCode(code))
local before=section.AvailableChestCount
WaystoneDispatchLocation(333371,'Lampmaster Wing - Rope behind single Steel Chevaliere')
assert(section.AvailableChestCount==before-1)
assert(not Tracker:FindObjectForCode('FreeAim').Active)
Tracker:FindObjectForCode('FreeAim').Active=true
assert(Tracker:ProviderCountForCode('FreeAim')>0)
local file=assert(io.open('locations/logics/the_crows.json'));local source=file:read('*all');file:close()
assert(not source:find('[PaintedPower]',1,true))
assert(source:find('"FreeAim"',1,true))
WaystoneDispatchClear({options={shuffle_free_aim=1}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(section.AvailableChestCount==before)
assert(not Tracker:FindObjectForCode('FreeAim').Active)
