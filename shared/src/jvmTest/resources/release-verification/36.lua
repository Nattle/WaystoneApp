Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
for _,v in ipairs({true,false,0,1,2}) do
 local encounters={}
 for k in pairs(ENCOUNTER_MAPPING) do encounters[k]={} end
 local slot={encounter_by_method=encounters,level_by_region={},options={shinysanity=v},dark_areas={},starting_town='Nuvema Town',all_dexsanity_numbers={},disallowed_all_seen={}}
 WaystoneDispatchClear(slot)
 local errors=WaystoneDrainCallbackErrors()
 assert(errors=='',errors)
 assert(Tracker:FindObjectForCode('shinysanity').AcquiredCount==(type(v)=='boolean' and (v and 1 or 0) or v))
end
