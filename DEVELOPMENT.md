# Block Cannon - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

## Firing from another mod

`Shots.fire` is the one way anything is fired. A cannon in the world can also be used as it stands: `CannonBlockEntity` is a container (slot 0 gunpowder, slot 1 the load) with `aim(yaw, pitch)` to point it at once, `swing(yaw, pitch)` to turn it a tick at a time, and `light(by)` to fire it in somebody's name. `Ballistics.aim` works out the pitch that reaches a mark.

Whose shot it is decides what it may do:

| Fired by | Hurts players | Changes blocks |
|----------|---------------|----------------|
| A player | Those they could hurt by hand | What they could change by hand |
| A mob | Yes, and never its own side | Only by a blast, and only with `mob_griefing` on |
| Nobody | No | No |

## Tests

`./gradlew test` covers the ballistics and the effect files. `./gradlew runClientGameTest -Ptest.level=full` uses a cannon by hand and fires the loads. `-Ppictures` takes the pictures.
