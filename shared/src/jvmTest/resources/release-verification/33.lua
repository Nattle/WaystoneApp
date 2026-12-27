-- Metroid Prime 1.2.1: artifact provider count and progressive bombs.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({trick_deny_list={},trick_allow_list={}})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local required=assert(Tracker:FindObjectForCode('RequiredArtifacts'))
local artifacts=assert(Tracker:FindObjectForCode('Artifacts'))
for _,count in ipairs({1,6,12}) do
 required.AcquiredCount=count
 artifacts.AcquiredCount=count-1
 assert(not has_required_artifact_count())
 artifacts.AcquiredCount=count
 assert(has_required_artifact_count())
end
local bombs=assert(Tracker:FindObjectForCode('Bombs'))
assert(bombs.CurrentStage==0)
WaystoneDispatchItem(0,5031054,'Progressive Bombs',1)
assert(bombs.CurrentStage==1)
WaystoneDispatchItem(1,5031054,'Progressive Bombs',1)
assert(bombs.CurrentStage==2)
WaystoneDispatchItem(1,5031054,'Progressive Bombs',1)
assert(bombs.CurrentStage==2)
WaystoneDispatchClear({trick_deny_list={},trick_allow_list={}})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(bombs.CurrentStage==0)
