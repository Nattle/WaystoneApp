#!/usr/bin/env python3
"""Verifies that each APWorld built from Archipelago source imports in the staged runtime."""

from __future__ import annotations

import argparse
from pathlib import Path


def verify_core_rules() -> None:
    """Exercise 0.6.8 rule semantics using the staged upstream implementation."""
    from BaseClasses import CollectionState, MultiWorld
    from worlds.AutoWorld import World
    from rule_builder.rules import And, AtLeast, Has

    multiworld = MultiWorld(1)
    world = World(multiworld, 1)
    multiworld.worlds[1] = world
    state = CollectionState(multiworld)
    rule = AtLeast(2, Has("A"), Has("B"), Has("C")).resolve(world)
    assert not rule(state)
    state.prog_items[1]["A"] = 1
    assert not rule(state)
    state.prog_items[1]["B"] = 1
    assert rule(state)
    assert And().resolve(world)(state)
    assert Has("missing", 0).resolve(world)(state)
    assert state.has_from_list([], 1, 0)
    assert state.has_from_list_unique([], 1, 0)
    assert state.has_group("missing", 1, 0)
    assert state.has_group_unique("missing", 1, 0)
    print("Verified upstream 0.6.8 rule semantics")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--modules", type=Path, required=True)
    args = parser.parse_args()

    # PYTHONPATH is supplied by Gradle before this module is imported.
    from packsanity_ut_adapter import MobileUniversalTracker

    verify_core_rules()

    archives = sorted((args.modules / "bundled-apworlds").glob("*.apworld"))
    if not archives:
        raise RuntimeError("No bundled APWorld archives were staged")
    for archive in archives:
        MobileUniversalTracker().load_world(str(archive), archive.stem)
        print(f"Verified bundled APWorld: {archive.name}")


if __name__ == "__main__":
    main()
