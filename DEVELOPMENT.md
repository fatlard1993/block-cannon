# Block Cannon - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

## The woods and the trims

`generate_cannons.py` writes everything there is one of for each plank (blockstate, models, item, recipe, loot table, names) and the trims on a barrel, from vanilla's own files. Edit the script or the template models it points at, never its output, and run it again after a Minecraft version bump. The list of woods in `BlockCannon` has to match, and the full game test fails when vanilla has a plank with no cannon.

What Smithing Templates may trim is that mod's own item tag, which this one adds its cannons to; neither mod needs the other.

## Firing from another mod

`Shots.fire` is the one way anything is fired. A cannon in the world can also be used as it stands: `CannonBlockEntity` is a container (slot 0 gunpowder, slot 1 the load) with `aim(yaw, pitch)` to point it at once, `swing(yaw, pitch)` to turn it a tick at a time, and `light(by)` to fire it in somebody's name. `Ballistics.aim` works out the pitch that reaches a mark.

Whose shot it is decides what it may do:

| Fired by | Hurts players | Changes blocks |
|----------|---------------|----------------|
| A player | Those they could hurt by hand | What they could change by hand |
| A mob | Yes, and never its own side | Only by a blast, and only with `mob_griefing` on |
| A villager | No, and nobody else but monsters | As any mob |
| Nobody | No | No |

## Shipwrecks

`Wrecks` adds cannons as the game builds each piece of a wreck, at places written down from the game's own structure files. `WrecksTest` reads those files, so it fails if an update moves a deck. Nothing is done to a chunk that already exists.

## Aboard Big Boats

A block on a ship under way has a place of its own far above the world, and its block entity lives there. A cannon asks `Berth` where it really is, which way it has been turned and how fast it is going. `ShipsDeck` is the only class that names Big Boats' own, and `Aboard` reaches it only when a new enough one is installed. Big Boats never tells a block entity that its ship has docked, so a cannon at sea looks each tick whether it is still hers and takes its barrel down when it is not.

## The fleet battle

`FleetCannons` puts cannons in Big Boats' fleet battle and says what a shot does to a ship there. Big Boats makes it, through the `big-boats-fleet-battle` entrypoint, when PvP Dimensions loads the battle. Nothing else names it: `Landing` tells `Targets` about each shot that lands, and until the battle is there nobody answers. Whose ship may be hurt is Big Boats' to decide (`Broadside`).

Building needs `../big-boats` and `../pvp-dimensions` built first.

## Tests

`./gradlew test` covers the ballistics and the effect files. `./gradlew runClientGameTest -Ptest.level=full` uses a cannon by hand and fires the loads. With `-Ptest.addMods=<a folder with Big Boats' jar>` it also sails one, and with PvP Dimensions' jar there too it fights a fleet battle; without, `TiesTest` and `FleetTest` print that they were not tried. `-Ppictures` takes the pictures.
