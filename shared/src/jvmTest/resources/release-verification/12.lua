Archipelago.PlayerNumber=1
for _,options in ipairs({{floor_sanity=2,fish_sanity=4,shop_sanity=1},{floor_sanity=1,fish_sanity=2,shop_sanity=0},{floor_sanity=0,fish_sanity=0,shop_sanity=1}}) do
 WaystoneDispatchClear({options=options})
 local errors=WaystoneDrainCallbackErrors();assert(errors=='',errors)
 assert(Tracker:FindObjectForCode('floor_sanity_setting').CurrentStage==options.floor_sanity)
 assert(Tracker:FindObjectForCode('fish_sanity_setting').CurrentStage==(options.fish_sanity==4 and 3 or options.fish_sanity))
 assert(Tracker:FindObjectForCode('shop_sanity_setting').CurrentStage==options.shop_sanity)
end
