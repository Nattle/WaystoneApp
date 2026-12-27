-- Original 1.5.1 archive: characterize failures, not a compatibility pass.
Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
Archipelago.MissingLocations={3626006}
Archipelago.CheckedLocations={}
assert(DefaultAll==nil and DefaultSecrets==nil)
assert(type(ResetAll)=='function' and type(ResetSecrets)=='function')
local identity={}
for id in pairs(FULL_MAPPING) do identity[id]=tonumber(id) end
local slot={AreaRando=identity,CompletionType=0,MoveRandoVec=0}
for _,painting in ipairs({'absent','zero','enabled'}) do
  if painting=='absent' then slot.PaintingRando=nil elseif painting=='zero' then slot.PaintingRando=0 else slot.PaintingRando=1 end
  WaystoneDispatchClear(slot)
  local errors=WaystoneDrainCallbackErrors()
  assert(errors:find('DefaultAll',1,true), painting..': '..errors)
end
local shuffled={}
for id,value in pairs(identity) do shuffled[id]=value end
shuffled['91'],shuffled['241']=shuffled['241'],shuffled['91']
slot.AreaRando=shuffled
WaystoneDispatchClear(slot)
local errors=WaystoneDrainCallbackErrors()
assert(errors:find('DefaultSecrets',1,true),errors)
shuffled['171'],shuffled['191']=shuffled['191'],shuffled['171']
WaystoneDispatchClear(slot)
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(Tracker:FindObjectForCode('__setting_100').Active)
