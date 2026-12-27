-- Early FFR release: scoped receipt/reset characterization, not full game certification.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local lute=assert(Tracker:FindObjectForCode('lute'))
assert(not lute.Active)
WaystoneDispatchItem(0,257,'Lute',1)
assert(lute.Active)
WaystoneDispatchClear({})
errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
assert(not lute.Active)
