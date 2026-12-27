-- Oracle of Ages map preview: connection fields, companion and difficulty projection.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
Archipelago.Seed='preview-verification'
Archipelago.MissingLocations={}
Archipelago.CheckedLocations={}
WaystoneDispatchClear({options={animal_companion=1,logic_difficulty=1,shuffle_dungeons=0,required_essences=6}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(Tracker:FindObjectForCode('companions').CurrentStage==2)
assert(Tracker:FindObjectForCode('allessence').CurrentStage==6)
