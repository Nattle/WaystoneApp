-- Crystal 12.1.2: interior marker visibility and Fly rule, plus desktop spacing assets.
local file=assert(io.open('locations/submaps_deep_single.json'));local source=file:read('*all');file:close()
assert(source:find('Route5CleanseTagHouse',1,true))
file=assert(io.open('layouts/slots/pokedex/inlogic_new.json'));source=file:read('*all');file:close()
assert(source:find('170,34',1,true))
