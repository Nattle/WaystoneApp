Archipelago.PlayerNumber=1
WaystoneDispatchClear({goal=40,randomize_abilities=1,shuffle_clock_antis=1,knowledge_logic=1,scramble_tetrominos=0})
assert(WaystoneDrainCallbackErrors()=='')
assert(Tracker:FindObjectForCode('goal').AcquiredCount==40)
assert(Tracker:FindObjectForCode('knowledge').CurrentStage==1)
assert(Tracker:FindObjectForCode('abilities').CurrentStage==1)
for i=0,2 do WaystoneDispatchItem(i,0xFE502,'Cube Bit',1) end
assert(Tracker:FindObjectForCode('bit').AcquiredCount==3)
WaystoneDispatchItem(3,0xFE511,'Carry',1)
assert(Tracker:FindObjectForCode('carry').Active)
WaystoneDispatchClear({goal=32,randomize_abilities=0,shuffle_clock_antis=0,knowledge_logic=0,scramble_tetrominos=1})
assert(Tracker:FindObjectForCode('goal').AcquiredCount==32)
assert(Tracker:FindObjectForCode('bit').AcquiredCount==0)
assert(Tracker:FindObjectForCode('knowledge').CurrentStage==0)
