# Local pack layout research — 2026-10-06

Scope: static inspection of layout JSON/JSONC in 199 local ZIP archives, followed by targeted
real Lua 5.4 loading of FFXII 0.3.3 (`standard`), Star Fox 64 (`classic`), Celeste 2.1.0
(`map_tracker_with_logic`), Minish Cap (`AP`), Emerald 2.1.1 (`standard`) and ALttP beta-10
(`Map Tracker - AP`). This is not the full local-pack corpus suite. Ten layout files could not
be parsed by the inspection script; the scan does not establish compatibility of every variant.

## Findings and corrections

| Case | Evidence | Implemented behavior |
| --- | --- | --- |
| Decorative navigation canvases | Celeste's Berry Journal contains 1,501 unique references: `berry_farm_0` through `berry_farm_1499`, plus the golden decoration. | Omit supplemental canvases from inventory, keeping objects registered for Lua. |
| Primary inventory canvases | FFXII has thirteen Esper toggles arranged in a circle. Blanket canvas exclusion hid them. | Render primary canvases using pack coordinates and sizes; preserve ordinary item controls. An original-file fixture guards all thirteen. |
| Layered diagrams | Star Fox has 25 overlapping 417×155 layers with `canvas_depth`. | Preserve stable depth ordering and show the route diagram; a chooser makes overlapping controls reachable. Original image/layout fixtures protect the geometry. |
| Named map helpers | Celeste's map headers previously leaked a 104-cell Maps inventory group. | Apply the same leaf map-page boundary to inline and named helpers. Preserve tracker chrome with nested map navigation, including ALttP's inventory beside its map legend. |
| Nested reference pages | Celeste's logic variant previously yielded 1,519 groups and 26,057 cell references for only 267 unique codes. | Preserve complete chapter/side/room tab ancestry, compose only the selected branch, keep captions and reuse repeated item projections. Selecting Logic Directory yields one visible leaf page. |
| Scrollable settings | Minish Cap wraps meaningful shuffle/logic/settings controls in `scroll` containers. | Preserve these wrappers' contents; extracted fixtures guard the controls. |
| Existing large tables | Emerald's Pokédex and ALttP's reference pages use composed grids. | Retain their existing geometry and navigation; targeted original-archive checks serve as controls against broad filtering. |

The renderer supports item-backed primary canvases and composed item reference pages. It does
not promise arbitrary desktop widget parity or expose supplemental decorative canvases as mobile
inventory. No global item-count caps, static-item exclusions or game-specific production filters
are used. Large inventories and repeated cells in genuine tables remain valid pack behavior.

Regression coverage combines shared unit tests, compact original pack fixtures, targeted Lua
archive loading and rendered canvas review. The optional Android smoke extension downloads
Celeste, FFXII and Star Fox into a disposable emulator and checks presentation-specific events,
including image readiness. See [Android smoke tests](android-smoke-tests.md) for execution and
limitations and [the parity audit](poptracker-pack-parity-audit.md) for the supported contract.
