-- Metroid Fusion 1.0.9: nested item mapping and revised security access logic.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local beam=assert(Tracker:FindObjectForCode('bc'))
assert(not beam.Active)
WaystoneDispatchItem(0,4,'Charge Beam',1)
assert(beam.Active)
Tracker:FindObjectForCode('high').Active=true
assert(canGetSector3SecurityAccessItem()==true)
Tracker:FindObjectForCode('high').Active=false
Tracker:FindObjectForCode('space').Active=false
Tracker:FindObjectForCode('Walljumps').CurrentStage=0
assert(canGetSector3SecurityAccessItem()==AccessibilityLevel.SequenceBreak)
Tracker:FindObjectForCode('Walljumps').CurrentStage=1
assert(canGetSector3SecurityAccessItem()==true)
WaystoneDispatchClear({})
assert(not beam.Active)
local file=assert(io.open('locations/locations.jsonc'))
assert(file:read('*all'):find('Sector 6 Catacombs',1,true));file:close()

-- Low combat without freezing leaves shinespark security access as sequence break
for _,c in ipairs({'bc','dm','screw','mb','bi','mi','md','high','space'}) do Tracker:FindObjectForCode(c).Active=false end; Tracker:FindObjectForCode('speed').Active=true; Tracker:FindObjectForCode('Shinesparks').CurrentStage=2; Tracker:FindObjectForCode('Combat').CurrentStage=0; assert(canGetSector3SecurityAccessItem()==AccessibilityLevel.SequenceBreak)

-- Freezing permits low-combat shinespark access
Tracker:FindObjectForCode('bi').Active=true; assert(canGetSector3SecurityAccessItem()==true)

-- High combat permits shinespark without freezing
Tracker:FindObjectForCode('bi').Active=false; Tracker:FindObjectForCode('Combat').CurrentStage=2; assert(canGetSector3SecurityAccessItem()==true)

-- No speed returns sequence break at high combat
Tracker:FindObjectForCode('speed').Active=false; assert(canGetSector3SecurityAccessItem()==AccessibilityLevel.SequenceBreak)
