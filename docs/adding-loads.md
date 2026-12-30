# Adding loads

What a load does is a file in `data/<your namespace>/cannon_effect/`. A mod or a data pack can ship as many as it likes, and `/reload` reads them again. A whole block with no file of its own hits by how hard it is and stands where it lands.

```json
{
	"loads": ["minecraft:bookshelf", "#minecraft:planks"],
	"damage": 3,
	"shove": 1.2,
	"burst": {
		"radius": 4,
		"effects": [{ "id": "minecraft:slow_falling", "seconds": 5 }]
	}
}
```

Only `loads` is needed.

| Field | What it says | Left out |
|-------|--------------|----------|
| `loads` | Item ids, or item and block tags with a `#` | |
| `priority` | The higher wins where two files name one load the same way. An id always beats a tag | 0 |
| `speed` | How fast it flies beside other loads, 0.1 to 2 | 1 |
| `damage` | A direct hit at a middling charge. One gunpowder halves it, eight add half again | By how hard the block is |
| `shove` | How hard whoever it hits is pushed, 0 to 5 | 0.5 |
| `bounces` | How many times it bounces before it lands, to 10 | 0 |
| `spray` | Bursts from the barrel over what is close in front, and does not fly | false |
| `wear` | Goes on the head it hits, if that head is bare and the hit hurts. Never on an armor stand | false |
| `blast` | An explosion: `radius`, `per_powder` added for each gunpowder, `fire`, `breaks`, `hurts` | None |
| `burst` | Everyone near where it lands: `radius`, `freeze` and `burn` in seconds, `douse`, `cure`, and `effects` | None |
| `lands` | `placed`, `dropped` or `spent` | `placed` |

TNT is a `blast` with a `radius` of 4.

To let in a block that is not quite whole, add it to the item tag `block-cannon-justfatlard:also_loads`. To keep one out, add it to `block-cannon-justfatlard:never_loads`.
