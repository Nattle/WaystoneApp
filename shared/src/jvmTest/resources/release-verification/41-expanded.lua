-- Preview archive only; synthetic options and item events, not a generated seed.
Archipelago.PlayerNumber = 1
Archipelago.TeamNumber = 0
Archipelago.Seed = 'preview-a'
Archipelago.MissingLocations = {}
Archipelago.CheckedLocations = {}
function previewClear(seed, player, shuffle)
    Archipelago.Seed = seed
    Archipelago.PlayerNumber = player
    WaystoneDispatchClear({options={animal_companion=1, logic_difficulty=1,
        shuffle_dungeons=shuffle or 0, required_essences=6}})
    assert(WaystoneDrainCallbackErrors() == '')
end
