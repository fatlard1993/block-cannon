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
| Nobody | No | No |

## Shipwrecks

`Wrecks` adds cannons as the game builds each piece of a wreck, at places written down from the game's own structure files. `WrecksTest` reads those files, so it fails if an update moves a deck. Nothing is done to a chunk that already exists.

## Tests

`./gradlew test` covers the ballistics and the effect files. `./gradlew runClientGameTest -Ptest.level=full` uses a cannon by hand and fires the loads. `-Ppictures` takes the pictures.
