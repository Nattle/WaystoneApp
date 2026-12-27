assert(Tracker:AddItems("items.json"))
assert(Tracker:AddMaps("maps.json"))
assert(Tracker:AddLocations("locations.json"))
assert(Tracker:AddLayouts("layouts.json"))

function relayReady()
    return Tracker:ProviderCountForCode("relay_switch") > 0
        and AccessibilityLevel.Normal or AccessibilityLevel.None
end
