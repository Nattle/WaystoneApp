-- Red/Blue 3.2.0: Items Only variant must retain HM badge overlays in its asset source.
local file=assert(io.open('items/items.json'));local source=file:read('*all');file:close()
assert(source:find('overlay|images/overlays/boulderextra.png',1,true))
assert(Tracker:FindObjectForCode('cut'))
