-- DKC3 1.1.0: own mapping is structured as level/section, not generic @code.
Archipelago.PlayerNumber=1
WaystoneDispatchClear({active_levels={"Lakeside Limbo"},krematoa_bonus_coin_cost=5,number_of_banana_birds=15,percentage_of_banana_birds=80})
local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
local coins=assert(Tracker:FindObjectForCode('bonus_coins'))
assert(coins.AcquiredCount==0)
WaystoneDispatchItem(0,0xDC3003,'Bonus Coin',1)
assert(coins.AcquiredCount==1)
assert(not KrematoaLevelCost(1))
for i=1,4 do WaystoneDispatchItem(i,0xDC3003,'Bonus Coin',1) end
assert(KrematoaLevelCost(1))
local section=assert(Tracker:FindObjectForCode('@W1-1/Flag'))
local before=section.AvailableChestCount
WaystoneDispatchLocation(0xDC3000,'Lakeside Limbo - Flag')
assert(section.AvailableChestCount==before-1)
