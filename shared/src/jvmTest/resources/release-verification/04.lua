local f=assert(io.open('locations/nozzle_boxes.json','r')); local text=f:read('*all'); f:close()
assert(text:match('Rocket Box %(Ricco%).-"%$rocket"'))
assert(text:match('Rocket Box %(Pianta%).-"%$spray, %$yoshi, %$rocket"'))
assert(text:match('Rocket Box %(Corona%).-"%$spray, %$hover, %$rocket"'))
assert(text:match('Turbo Box %(Noki%).-"%$hover, %$turbo"'))
for _,code in ipairs({'fludd','hover','rocket','turbo'}) do Tracker:FindObjectForCode(code).Active=false end
assert(not rocket()); assert(not turbo()); assert(not hover()); assert(not splasher())
Tracker:FindObjectForCode('hover').Active=true
assert(splasher() and hover() and not rocket() and not turbo())
Tracker:FindObjectForCode('rocket').Active=true
assert(rocket() and hover()); assert(not (spray() and hover() and rocket()))
Tracker:FindObjectForCode('fludd').Active=true
assert(spray() and hover() and rocket())
Tracker:FindObjectForCode('turbo').Active=true
assert(hover() and turbo() and splasher())
