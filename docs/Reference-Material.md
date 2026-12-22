Void emulates RuneScape as it was in January 2011 (revision 634). This page covers where to find information about how the game behaved, how far to trust it, and how to record where it came from.

There's no single source of truth so we have to use a combination of different sources to piece together how things worked.

## Sources

### Wikis

The [RuneScape 3 wiki](https://runescape.wiki/) and [Old School RuneScape (OSRS) wiki](https://oldschool.runescape.wiki/) are good places to start. Current pages describe the current game, so use a page's "View history" tab to find an older version, and link to that version (the URL with `?oldid=`).

OSRS was branched from a 2007 copy of the game and has since gone its own way, so treat differences between it and 634 as expected.

### Packet recordings

Recording the live games with [RSProx](https://rsprox.net/) gives exact RS3 and OSRS behaviour. It is the best source available, **but only if the behaviour hasn't been updated since the revision you're targeting**. Keep in mind that:

- OSRS uses different ids, so recorded ids need [mapping to 634](#finding-ids).
- RS3 has had a lot of content replaced over the years.

### Old fan sites

Some old websites hold information which was never updated. Browse them on the [Wayback Machine](https://web.archive.org/), picking a snapshot from around early 2011:

- RuneHQ (`runehq.com`)
- Tip.It (`tip.it`)
- Zybez (`zybez.net`)

### YouTube

Videos are a strong source of evidence, as they show the behaviour as it was. Add `before:2012` to a search to filter for old uploads. Finding a clip of a specific behaviour is manual work and can be hard.

Link to the moment in question using a timestamp (`?t=`) but make sure to remove any tracking links (`si=`).

### Other servers

Using other servers' source code as a reference is generally not advised, as the quality is not great.

The exception is 2004scape / [Lost City](https://github.com/LostCityRS/Engine-TS), which has the most accurate engine mechanics and generally does far more due diligence. It targets 2004, so it is a reference for how the engine works rather than for 2011 content.

## Finding ids

It can be hard to find the correct id for an animation, graphic, object or NPC. These tools help:

|                       Tool                        |                Use                |
|---------------------------------------------------|-----------------------------------|
| [gameval.z-kris.com](https://gameval.z-kris.com/) | Search OSRS and RS3 id lists      |
| [cache.z-kris.com](https://cache.z-kris.com/)     | Search and compare caches         |
| [Cache viewer](cache-viewer)                      | Browse the definitions in a cache |

## Finding spawns

Mejrs' map searches for NPC spawns in the current game worlds:

- RS3: `https://mejrs.github.io/?npcid=2890`
- OSRS: `https://mejrs.github.io/osrs?npcid=5945`

Replace the number with the id you're looking for, using that game's id.

Many maps have been moved around over the years, so neither world is a great source for 634 spawn data. It is a good place to start, not the final answer.

## Recording your sources

Use a comment to document the source of the reference material for a message, mechanic or behaviour. This applies to `.kt` scripts and `.toml` config files.

```kotlin
// https://runescape.wiki/w/Transcript:Mrs_Gord
```

```kotlin
// https://youtu.be/DQx_Dmc12O4?t=30
exp(Skill.Agility, 7.5)
```

```toml
# Source: https://classic.runescape.wiki/w/Low_Fence_%28Lumber_Mill%29
```

If something is made up, unknown or a placeholder, mark it clearly with a `TODO` which says what is uncertain:

```kotlin
message("You manage to mine some minerals.") // TODO proper message
```

```toml
# TODO which pit belongs to the west and north traps is unverified
```

A `TODO` tells the next person what still needs checking.
