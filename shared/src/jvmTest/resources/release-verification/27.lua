-- Doom v1.2.3: all episode combinations request their matching layout.
for mask=0,15 do
 for episode=1,4 do Tracker:FindObjectForCode('ep'..episode).CurrentStage=(mask>>(episode-1))&1 end
 OnChangeEpisodes()
 local expected='layouts/Map/'
 local parts={}
 for episode=1,4 do if (mask>>(episode-1))&1==1 then table.insert(parts,tostring(episode)) end end
 expected=expected..(#parts==0 and 'Overworld' or 'ep'..table.concat(parts,'+'))..'.json'
 if mask==15 then expected='layouts/tabs.json' end
 assert(WaystoneRegisteredLoadEvents(''):find(expected,1,true),expected)
end
