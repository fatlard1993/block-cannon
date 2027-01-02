# Block Cannon

A cannon you pack with gunpowder and load with almost any block, then aim every way and fire. What you load decides what it does.

![Four cannons on a lawn, on mounts of spruce, cherry, warped and dark oak planks, their iron barrels pointing level, up at a slant, nearly straight up and a little down](screenshots/cannons.jpg)

## The cannon

Five iron ingots, a flint and steel and three planks of one wood. Its mount is made of those planks, and there is one for every wood:

```
iron    iron             iron
iron    flint and steel  iron
planks  planks           planks
```

With [Smithing Templates](https://github.com/fatlard1993/smithing-templates) installed, a cannon takes any armor trim at the smithing table. The barrel wears it, and keeps it when you mine the cannon and set it down again.

![Thirteen cannons in rows, one on each wood's planks, their barrels trimmed in gold, diamond, copper, emerald, redstone and other metals](screenshots/trimmed.jpg)

The mount stays where you put it. The barrel turns all the way round, and straight up or down.

| To | Do this |
|----|---------|
| Pack it | Click it with gunpowder, one for each click, up to 8, or hold the button. More flies further and hits harder |
| Load it | Click it with a whole block or a full bucket |
| Aim it | Click it with anything else, or an empty hand, to take hold. The barrel follows where you look |
| Reload it | Keep hold and keep looking at your target: use gunpowder or a load anywhere, and it goes into the cannon |
| Fire it | Punch, once you have hold of it. The fuse burns for half a second |
| Let go | Sneak, or walk away |
| Empty it | Sneak and click it with an empty hand |

While you have hold of a cannon that is packed and loaded, a yellow ring shows where the shot will come down, outlined through whatever is in the way. Only you see it. It does not count people or animals in between, and a load that sprays has none.

One gunpowder lobs a block about 14 blocks. Eight throw it well over 100.

Flint and steel on a cannon nobody is holding fires it the way it points, and so does redstone. Hoppers and droppers pack and load it, and a comparator reads what is in it.

A shot fired that way belongs to whoever last set the cannon down or clicked it, as long as they are in the same dimension. With nobody to answer for it, it places and breaks nothing and hurts no player: a block just drops where it lands. So a redstone cannon left running builds nothing once its owner has gone.

## Where to find one

Some shipwrecks have a cannon or two at the gaps in their rails, now and then still packed. That is in land made after the mod is installed: a wreck already in your world stays as it is.

## Aboard a ship

With [Big Boats](https://github.com/fatlard1993/big-boats) 1.9.0 or newer, a cannon built into a ship works while she sails. Pack it, load it, take hold and fire as you would ashore. The barrel turns with her, and what is packed, the aim and the trim all come through docking.

Your own ship's sides do not stop your shot on its way out. Outside a [fleet battle](#in-a-fleet-battle), a shot that comes down on a ship under way hurts whoever it hits, but breaks, burns and builds nothing on her. A block or a full bucket drops on her deck instead. TNT still goes off and hurts whoever is near, and it and the other loads that are used up ashore are used up here too.

## In a fleet battle

![Two sloops broadside to broadside on the sea under a cliff, one with a red sail and one with a blue, a cannon in the rail on each side and smoke over the two that have just fired](screenshots/fleet-battle.jpg)

With Big Boats 1.9.4 or newer and [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions), the [fleet battle](https://github.com/fatlard1993/big-boats/blob/main/docs/fleet-battle.md) is fought with cannons. A sloop has one in the rail on each side, a two-master two. Every sailor is handed 32 gunpowder and 6 iron blocks with the rest of their kit, and the four TNT they carry fit a barrel too.

Here, and only here, a shot hurts the ship it strikes:

| Load | What it does to their ship |
|------|----------------------------|
| Iron and the other heavy metals, obsidian | Knocks out a few blocks of her hull. On the helm, takes 2 to 5 of its 20 strength, more for more powder |
| TNT | What TNT does there anyway: a big hole, and a helm broken outright from right beside it |
| Magma, netherrack, lava | Sets her alight where it lands |
| Ice, snow, water | Puts out what burns near where it lands, on either ship |
| Any other block | Nothing to her hull. On the helm, a point or two for a hard one |

Whoever is steering stands right up against the helm, so a shot that hits their pilot hits the helm as well. Your own ship takes no harm from your shots, except from TNT, which goes off for everyone. **Cannons** on the preset's Game tab turns them off.

## What each load does

| Load | What happens |
|------|--------------|
| Any whole block | Hits by how hard the block is, then stands where it landed |
| Iron, gold, copper, netherite, obsidian | The hardest hit. Cracks a small hole, and drops for you to fetch |
| TNT | Blows up where it lands |
| Slime | Bounces three times and knocks whoever it hits flying |
| Honey | Whoever is near where it lands can hardly walk |
| Ice, snow | Freezes and slows whoever is near, and puts out fires |
| Magma, netherrack | Sets fire to where it lands |
| Gravel | Bursts from the barrel at everything close in front |
| Sand, soul sand | The same, softer, and blinds them |
| Wool, hay, leaves, moss | A big push that does not hurt |
| Glowstone and other lamps | Everyone near glows, and can be seen through walls |
| Carved pumpkin | Lands on the head it hits |
| Water, or fish in water | Spills where it lands, puts out fires, and the fish swim off |
| Lava, powder snow | Spills where it lands |
| Milk | Takes every potion effect off whoever is near |

Buckets drop empty where they land. A block that cannot stand where it hit drops there instead. TNT, ice, snow, magma, netherrack, gravel and sand are used up.

A block with something of its own stays out: one with a name, or with things in it. So do blocks that cannot be mined.

[Adding your own loads](docs/adding-loads.md) takes one small file in a data pack or a mod.

## For server owners

A shot can do what its gunner could do by hand, and nothing more. A block is placed as if they placed it, a bucket emptied as if they emptied it, and a blast is theirs, so land and builds that are protected from them are protected from their cannon. Players on one team with friendly fire off cannot hurt each other with one. A shot whose gunner has left the game, or is in another dimension, breaks and places nothing and hurts no player.

Four settings are on the mod's page of the mod menu, and in `config/block-cannon-justfatlard.json`:

- **Shots change blocks**: off, what is fired drops where it lands, and nothing is broken, burned or placed
- **Shots in the air**: how many may fly at once on the whole server, 48 to begin with
- **Cannons in shipwrecks**: off, wrecks in newly made land have none
- **Landing mark**: off, a gunner is not shown where the shot will come down

With the `tnt_explodes` game rule off, nothing a cannon fires explodes.

### Pandorical

Block Cannon goes on the server only, with [Fabric API](https://modrinth.com/mod/fabric-api) beside it, and **[Pandorical](https://github.com/fatlard1993/pandorical) is required there and on every player's client**: the cannon is a new block, and a client without Pandorical has no entry for it.

### Development

Installing and testing are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
