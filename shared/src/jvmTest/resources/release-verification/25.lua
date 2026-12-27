Archipelago.PlayerNumber=1
Archipelago.TeamNumber=0
WaystoneDispatchClear({})
local id,code
for k,codes in pairs(LOCATION_MAPPING) do
 for _,c in ipairs(codes) do
  if c:sub(1,1)=='@' and Tracker:FindObjectForCode(c) then id=k;code=c;break end
 end
 if id then break end
end
assert(id,'No hintable location')
local section=Tracker:FindObjectForCode(code)
WaystoneDispatchRetrieved('_read_hints_0_1',{{location=id,finding_player=1,status=30,found=false}})
assert(section.Highlight==Highlight.Priority,'priority halo missing')
WaystoneDispatchRetrieved('_read_hints_0_1',{{location=id,finding_player=1,status=30,found=true}})
assert(section.Highlight==Highlight.None,'found halo not cleared')
WaystoneDispatchRetrieved('_read_hints_0_1',{{location=id,finding_player=2,status=30,found=false}})
assert(section.Highlight==Highlight.None,'other player hint used')
