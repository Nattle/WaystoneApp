local file=assert(io.open('manifest.json','r'))
assert(file:read('*all'):find('"platform": "gbc"',1,true))
assert(type(Tracker.FindObjectForCode)=='function')
-- This release changes only platform metadata; no invented slot data is replayed.
