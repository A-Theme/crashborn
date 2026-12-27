# Crashborn: game spec

Built by `tools/make_spec.py` from the files in `data/`. Edit the data, not this page. The names were approved on 26 December 2026 (see [CHARACTERS.md](CHARACTERS.md)).

## Where values come from

| Label | Meaning |
|---|---|
| `extracted` | Read directly from the old app's data files. |
| `estimated` | Not stated in the data; my reading of how the values fit together. |
| `needs-observation` | Not found; must be seen in the original app running on the tablet. |

## Still open

- **How a rival picks from its loadout** when a car lacks an item or level, and in what order it fills upgrade slots: my estimate.
- **What prize boxes give your two cars, and when**: the boxes in the old app hold items only for other cars, so your two cars earned upgrades with coins. Here a box opens the first time you win a match and gives one item of the kind and level shown, or a lower level, that the car you raced can use. If it has them all, it gives 500 coins.
- **The order in the workshop**: that level 2 of something needs level 1 first is my estimate. So is one level and one set of parts for each car model, shared by practice and real cars.
- **How the scan reads a track**: on 26 December 2026 the wheels of four real cars counted 34 cm on piece 34 and 22 cm on piece 33, and differed by 4 cm or more on 113 of 115 curves and by 2 cm or less on 178 of 180 straights (`observed`). That these pieces are driven from 34 to 33 is `observed` too: two scans that way round, and one the other way that you called the wrong way.
- **How many cars**: at most four in a race, one for each lane, and at most six connected: my estimate. The others sit out until you give them a seat in the Garage.
- **How close the three fastest kinds of rival get to the top speed** (88, 97 and 100 %): estimated. The two slow kinds have their own speed in the old app.
- **When a rival uses a boost, brakes or turns round**: the old app has no timing for these, so it is mine.
- **Rage moves of the big trucks**: left out. Their rules are not in the data I could read, and the campaign does not use big trucks.
- **Turning round on the track** (one gadget, only on some models you may buy later): the command follows the published car protocol, but no real car has been asked to do it yet.
- **Does a strip hit count as a knockout in Battle?** The old app gives it knockout damage, so I assume yes.
- **How each weapon and gadget looks and feels in play**: the numbers are known, but timing against real cars is not tested.
- **One goal contradicted itself in the old app** (match 5, goal 2): its text said short range but its rule checked for medium range. I follow the rule.

## Modes

| Mode | You win by | Weapons |
|---|---|---|
| Race | Laps | No |
| Battle Race | Laps | Yes |
| Battle | Knockouts | Yes |

The old app also had Hold the Lead and Time Trial. Their settings are in `data/rules.json`; the campaign does not use them.

## Campaign: 9 rivals, 3 tiers, 3 goals each (81 goals)

Each goal earns one star. A match opens when you have the total number of stars shown. All `extracted`.

### Bronze

| # | Rival | Mode | First to | Car level | Chapter | Opens at stars | Goal 1 (coins) | Goal 2 (coins) | Goal 3 (coins) |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Juno Vale | Race | 10 laps | 1 | 1 | 0 | Win a Race (185) | Win a Race on Four Corners (335) | Win a Race in under 120 s (338) |
| 2 | Odell Finch | Race | 15 laps | 1 | 1 | 1 | Win a Race (245) | Win a Race in under 100 s (425) | Win a Race on Long Oval (395) |
| 3 | Mags Tolliver | Battle | 3 knockouts | 1 | 1 | 2 | Win a Battle (309) | Win a Battle on Pretzel (459) | Win a Battle in under 90 s (504) |
| 4 | Ciro Bell | Battle | 4 knockouts | 1 | 1 | 4 | Win a Battle (369) | Win a Battle on Dogleg (519) | Win a Battle on Big Eight (519) |
| 5 | The Lund Twins | Battle Race | 12 laps | 2 | 2 | 6 | Win a Battle Race (460) | Win a Battle Race using a medium-range weapon (480) | Win a Battle Race in under 120 s (613) |
| 6 | Nana Brisk | Battle Race | 18 laps | 2 | 2 | 7 | Win a Battle Race (520) | Win a Battle Race on Dogleg (670) | Win a Battle Race using a long-range weapon (545) |
| 7 | Rook Adeyemi | Battle | 5 knockouts | 2 | 2 | 9 | Win a Battle (574) | Win a Battle on The Kink (724) | Win a Battle in under 90 s (769) |
| 8 | Teo Marsh | Race | 15 laps | 2 | 2 | 10 | Win a Race (630) | Win a Race while the rival drives Ironhorn (880) | Win a Race while the rival drives Ironhorn on Big Eight (1030) |
| 9 | Vesper Crane | Battle Race | 20 laps | 3 | 2 | 13 | Win a Battle Race (725) | Win a Battle Race while the rival drives Nightjar (975) | Win a Battle Race while the rival drives Nightjar using a short-range weapon in under 90 s (1195) |

### Silver

| # | Rival | Mode | First to | Car level | Chapter | Opens at stars | Goal 1 (coins) | Goal 2 (coins) | Goal 3 (coins) |
|---|---|---|---|---|---|---|---|---|---|
| 10 | Juno Vale | Race | 15 laps | 3 | 3 | 15 | Win a Race (775) | Win a Race on Pocket in under 80 s (1136) | Win a Race while the rival drives Nightjar in under 60 s (1273) |
| 11 | Odell Finch | Battle | 5 knockouts | 3 | 3 | 17 | Win a Battle (839) | Win a Battle on Big Eight (989) | Win a Battle on Cornercutter (989) |
| 12 | Mags Tolliver | Race | 25 laps | 4 | 3 | 18 | Win a Race (920) | Win a Race on Pretzel in under 180 s (1165) | Win a Race on Pretzel in under 130 s (1211) |
| 13 | Ciro Bell | Battle | 6 knockouts | 4 | 3 | 19 | Win a Battle (984) | Win a Battle driving Nightjar in under 120 s (1387) | Win a Battle driving Ironhorn in under 120 s (1387) |
| 14 | The Lund Twins | Battle Race | 20 laps | 4 | 4 | 21 | Win a Battle Race (1050) | Win a Battle Race on Four Corners in under 120 s (1353) | Win a Battle Race on Big Eight in under 150 s (1320) |
| 15 | Nana Brisk | Battle Race | 20 laps | 5 | 4 | 23 | Win a Battle Race (1135) | Win a Battle Race using a long-range weapon in under 90 s (1355) | Win a Battle Race using a medium-range weapon in under 120 s (1308) |
| 16 | Rook Adeyemi | Battle | 7 knockouts | 5 | 4 | 24 | Win a Battle (1189) | Win a Battle on Dogleg in under 80 s (1550) | Win a Battle on The Kink in under 90 s (1534) |
| 17 | Teo Marsh | Battle Race | 25 laps | 5 | 4 | 25 | Win a Battle Race (1255) | Win a Battle Race driving Ironhorn using a short-range weapon (1530) | Win a Battle Race driving Nightjar using a long-range weapon (1530) |
| 18 | Vesper Crane | Battle Race | 30 laps | 6 | 4 | 29 | Win a Battle Race (1340) | Win a Battle Race driving Nightjar on Big Eight (1740) | Win a Battle Race driving Ironhorn on Pretzel (1740) |

### Gold

| # | Rival | Mode | First to | Car level | Chapter | Opens at stars | Goal 1 (coins) | Goal 2 (coins) | Goal 3 (coins) |
|---|---|---|---|---|---|---|---|---|---|
| 19 | Juno Vale | Race | 25 laps | 6 | 5 | 30 | Win a Race (1390) | Win a Race on Pocket in under 130 s (1681) | Win a Race on Long Oval in under 160 s (1651) |
| 20 | Odell Finch | Battle | 10 knockouts | 7 | 5 | 32 | Win a Battle (1479) | Win a Battle using an area weapon (1494) | Win a Battle using a short-range weapon (1504) |
| 21 | Mags Tolliver | Battle Race | 35 laps | 7 | 5 | 34 | Win a Battle Race (1545) | Win a Battle Race while the rival drives Ironhorn on Long Oval (1945) | Win a Battle Race while the rival drives Nightjar on Four Corners (1945) |
| 22 | Ciro Bell | Battle Race | 35 laps | 8 | 5 | 35 | Win a Battle Race (1630) | Win a Battle Race using a medium-range weapon in under 90 s (1845) | Win a Battle Race using a long-range weapon in under 80 s (1866) |
| 23 | The Lund Twins | Battle | 11 knockouts | 8 | 6 | 36 | Win a Battle (1684) | Win a Battle on Big Eight in under 120 s (1987) | Win a Battle on Dogleg in under 120 s (1987) |
| 24 | Nana Brisk | Battle | 13 knockouts | 9 | 6 | 37 | Win a Battle (1769) | Win a Battle while the rival drives Nightjar using a short-range weapon (2044) | Win a Battle while the rival drives Ironhorn using a medium-range weapon (2039) |
| 25 | Rook Adeyemi | Race | 35 laps | 9 | 6 | 40 | Win a Race (1825) | Win a Race driving Nightjar on Dogleg (2225) | Win a Race driving Ironhorn on Big Eight (2225) |
| 26 | Teo Marsh | Race | 40 laps | 10 | 6 | 41 | Win a Race (1910) | Win a Race on Pretzel in under 230 s (2124) | Win a Race on The Kink in under 270 s (2106) |
| 27 | Vesper Crane | Battle | 15 knockouts | 10 | 6 | 44 | Win a Battle (1974) | Win a Battle while the rival drives Ironhorn in under 120 s (2377) | Win a Battle while the rival drives Nightjar in under 120 s (2377) |

## How each rival behaves (`extracted`)

| # | Rival | Loadout | Aggression | Speed | Dodging | Driving skill | Weapon style | Gadget style | Strip style | Prize box |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Juno Vale | purerace_t1_intro | lazy | relaxed | none | clumsy | lazy | lazy | never_use | weapon_1 |
| 2 | Odell Finch | purerace_t1_intro | low | novice | none | clumsy | lazy | lazy | lazy | gadget_1 |
| 3 | Mags Tolliver | battle_defensive_t1_intro | lazy | novice | some | clumsy | lazy | lazy | lazy | upgrade_1 |
| 4 | Ciro Bell | battle_defensive_t1_intro | lazy | novice | none | reckless | lazy | sloppy | lazy | weapon_1 |
| 5 | The Lund Twins | race_aggressive_t1_intro | lazy | novice | none | clumsy | sloppy | lazy | lazy | gadget_1 |
| 6 | Nana Brisk | race_defensive_t1 | low | relaxed | none | clumsy | chaotic | sloppy | chaotic | upgrade_1 |
| 7 | Rook Adeyemi | battle_aggressive_t1 | low | relaxed | none | reckless | sloppy | hyper | chaotic | weapon_1 |
| 8 | Teo Marsh | purerace_t1 | lazy | normal | none | clumsy | chaotic | sloppy | chaotic | gadget_1 |
| 9 | Vesper Crane | race_defensive_t1 | lazy | relaxed | none | reckless | spammy | lazy | chaotic | gadget_1 |
| 10 | Juno Vale | purerace_t2 | low | normal | some | reckless | spammy | sloppy | sloppy | upgrade_1 |
| 11 | Odell Finch | battle_aggressive_t2 | hostile | relaxed | none | clumsy | spammy | hyper | sloppy | gadget_1 |
| 12 | Mags Tolliver | purerace_t2 | low | relaxed | some | reckless | chaotic | hyper | sloppy | weapon_1 |
| 13 | Ciro Bell | battle_defensive_t2 | low | relaxed | some | reckless | chaotic | chaotic | sloppy | upgrade_1 |
| 14 | The Lund Twins | race_aggressive_t2 | hostile | normal | some | reckless | spammy | chaotic | seasoned | upgrade_1 |
| 15 | Nana Brisk | race_defensive_t2 | low | hyper | some | reckless | spammy | chaotic | seasoned | gadget_1 |
| 16 | Rook Adeyemi | battle_aggressive_t2 | hostile | normal | none | reckless | spammy | spammy | seasoned | upgrade_1 |
| 17 | Teo Marsh | race_defensive_t2 | hostile | hyper | some | reckless | spammy | chaotic | seasoned | weapon_1 |
| 18 | Vesper Crane | race_defensive_t2 | low | normal | some | mid | seasoned | hyper | spammy | upgrade_2 |
| 19 | Juno Vale | purerace_t3 | hostile | hyper | some | mid | seasoned | hyper | spammy | gadget_1 |
| 20 | Odell Finch | battle_aggressive_t3 | tactical | normal | some | reckless | seasoned | chaotic | spammy | upgrade_2 |
| 21 | Mags Tolliver | race_defensive_t3 | hostile | hyper | some | mid | seasoned | competent | spammy | weapon_2 |
| 22 | Ciro Bell | race_defensive_t3 | tactical | normal | some | expert | seasoned | competent | competent | gadget_1 |
| 23 | The Lund Twins | battle_aggressive_t3 | tactical | hyper | some | expert | competent | competent | competent | upgrade_2 |
| 24 | Nana Brisk | battle_defensive_t3 | tactical | speed_freak | tactical | reckless | competent | competent | competent | upgrade_3 |
| 25 | Rook Adeyemi | purerace_t3 | ultra | speed_freak | some | expert | competent | precise | competent | weapon_2 |
| 26 | Teo Marsh | purerace_t3 | tactical | speed_freak | tactical | mid | precise | precise | precise | upgrade_3 |
| 27 | Vesper Crane | battle_defensive_t3 | ultra | speed_freak | tactical | expert | precise | competent | precise | weapon_2 |

What each trait word means in numbers is in `data/rules.json` under `rival_traits`.

### Timing of weapons and gadgets (`extracted`)

Seconds between two uses, and in brackets how much further than its real reach the rival thinks the weapon goes: above 1 it wastes shots.

| Style | short range | medium range | long range | long range charged | area | mine | tractor | shield | scrambler |
|---|---|---|---|---|---|---|---|---|---|
| lazy | 6 ± 3 (1.4) | 6 (1.4) | 13 ± 7 (2) | 9 ± 3 | 6 ± 2 (1.5) | 10 ± 2 | 15 (0.7) | 11 (0.7) | 30 |
| chaotic | 0.75 ± 0.25 (2.5) | 0.7 ± 0.3 (2.5) | 3 ± 1 (3) | 4 ± 2 | 2 ± 1.5 (1.5) | 1.3 ± 0.2 | 0.9 (1.5) | 6 (2.7) | 10 (1.25) |
| sloppy | 1 ± 0.25 (1.5) | 2 (1.75) | 3 ± 1.5 (1.35) | 5 ± 1 | 2 ± 1.5 (1.3) | 1.9 ± 0.2 | 3 (1.3) | 0.2 | 15 (1.75) |
| seasoned | 2 ± 0.5 (1.25) | 1.5 (1.25) | 7 ± 5 (1.75) | 6.5 ± 1.5 | 3 ± 1.5 (1.3) | 2.7 ± 0.5 | 0.7 (0.8) | 0.2 (1.4) | 0.9 (1.75) |
| hyper | 2 ± 0.5 (1.25) | 1.5 (1.25) | 7 ± 5 (1.75) | 6.5 ± 1.5 | 3 ± 1.5 (1.3) | 2.7 ± 0.5 | 0.7 (0.8) | 0.2 (1.4) | 0.9 (1.75) |
| spammy | 0.9 ± 0.3 (1.75) | 1.5 (2) | 3 ± 0.3 (2) | 5 ± 1.5 | 1 ± 0.5 (1.5) | 1 ± 0.9 | 1.2 (1.5) | 0 (2.5) | 8 (1.5) |
| competent | 1 (1.2) | 2 (1.3) | 7 ± 5 (1.35) | 5 ± 1 (1.3) | 4 ± 1 | 1.5 ± 0.3 | 2 (0.8) | 0 (2) | 6 (1.4) |
| precise | 0.2 | 0 | 0 (1.2) | 3 ± 1 (1.1) | 1 ± 0.5 | 0.5 ± 0.1 | 1.2 | 0 | 3 (1.4) |

### The strip (`extracted`)

| Style | Goes for it, per 10 s | Keeps away, per 10 s | Crosses on purpose beside you |
|---|---|---|---|
| never_use | 0% | 0% | no |
| lazy | 5% | 0% | no |
| chaotic | 50% | 50% | no |
| sloppy | 75% | 20% | no |
| seasoned | 10% | 10% | yes |
| hyper | 10% | 10% | yes |
| spammy | 75% | 20% | yes |
| competent | 10% | 10% | yes |
| precise | 10% | 10% | yes |

## Rival loadouts on your two cars (`estimated` fit of `extracted` priority lists)

| Loadout | Car | Weapons, best first | Gadgets, best first | Upgrades the car has, first to last |
|---|---|---|---|---|
| battle_aggressive_t1 | Ironhorn | Popper 1, Thumper 1, Rattlebox 1, Doorknocker 1 | Towline 1, Static 1, Shellback 1 | attack slots 1, long range damage 1, medium range damage 1, support slots 1, medium range range 1, short range damage 1 |
| battle_aggressive_t1 | Nightjar | Popper 1, Ringburst 1, Buzzline 1, Scatterjack 1 | Towline 1, Kicker 1 | attack slots 1, long range damage 1, medium range damage 1, support slots 1, medium range range 1, short range damage 1, area range 1 |
| battle_aggressive_t2 | Ironhorn | Thumper 1, Thumper 2, Rattlebox 2, Doorknocker 1 | Towline 1, Static 1, Shellback 2 | attack slots 2, long range damage 2, armour 2, max energy 2, medium range damage 2, support slots 2, medium range range 2, short range damage 2 |
| battle_aggressive_t2 | Nightjar | Ringburst 1, Needle 2, Buzzline 1, Ringburst 2, Scatterjack 2 | Towline 1, Kicker 2 | attack slots 2, long range damage 2, medium range damage 2, medium range range 2, short range damage 2, area range 2 |
| battle_aggressive_t3 | Ironhorn | Thumper 1, Thumper 2, Rattlebox 3, Sleeper 2, Doorknocker 1 | Towline 1, Static 1, Shellback 2 | armour 3, max energy 3, medium range damage 3, medium range range 3 |
| battle_aggressive_t3 | Nightjar | Ringburst 1, Needle 2, Buzzline 1, Ringburst 2, Scatterjack 3 | Towline 1, Kicker 2 | attack slots 3 |
| battle_defensive_t1_intro | Ironhorn | Popper 1, Thumper 1, Rattlebox 1 | Shellback 1, Static 1, Towline 1 | rival energy handicap 2, support slots 1, attack slots 1, short range range 1, short range damage 1, medium range range 1, medium range damage 1 |
| battle_defensive_t1_intro | Nightjar | Popper 1, Ringburst 1, Buzzline 1, Needle 1 | Towline 1, Kicker 1 | rival energy handicap 2, support slots 1, attack slots 1, short range range 1, short range damage 1, medium range range 1, medium range damage 1 |
| battle_defensive_t2 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 2, Thumper 2 | Shellback 2, Static 1, Towline 1 | armour 2, short range damage 2, max energy 2, attack slots 2, short range range 2, support slots 2, medium range range 2, medium range damage 2, long range damage 2 |
| battle_defensive_t2 | Nightjar | Ringburst 1, Scatterjack 2, Ringburst 2, Buzzline 1, Needle 2 | Towline 1, Kicker 2 | short range damage 2, attack slots 2, short range range 2, area range 2, medium range range 2, medium range damage 2, long range damage 2 |
| battle_defensive_t3 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 3, Sleeper 2, Thumper 2 | Shellback 2, Static 1, Towline 1 | armour 3, max energy 3, medium range range 3, medium range damage 3 |
| battle_defensive_t3 | Nightjar | Ringburst 1, Scatterjack 3, Ringburst 2, Buzzline 1, Needle 2 | Towline 1, Kicker 2 | short range damage 3, attack slots 3, short range range 3 |
| purerace_t1 | Ironhorn | Popper 1, Thumper 1, Doorknocker 1, Rattlebox 1 | Shellback 1, Towline 1, Static 1 | max energy 1, support slots 1, armour 1, short range range 1, attack slots 1, short range damage 1, medium range damage 1, medium range range 1 |
| purerace_t1 | Nightjar | Popper 1, Ringburst 1, Scatterjack 1, Buzzline 1 | Kicker 1, Towline 1 | max energy 1, support slots 1, armour 1, short range range 1, attack slots 1, short range damage 1, medium range damage 1, medium range range 1 |
| purerace_t1_intro | Ironhorn | Popper 1, Thumper 1, Doorknocker 1, Rattlebox 1 | Shellback 1, Towline 1, Static 1 | rival energy handicap 3, support slots 1, armour 1, short range range 1, attack slots 1, short range damage 1, medium range damage 1, medium range range 1 |
| purerace_t1_intro | Nightjar | Popper 1, Ringburst 1, Scatterjack 1, Buzzline 1 | Kicker 1, Towline 1 | rival energy handicap 3, support slots 1, armour 1, short range range 1, attack slots 1, short range damage 1, medium range damage 1, medium range range 1 |
| purerace_t2 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 2, Thumper 2 | Shellback 2, Towline 1, Static 1 | max energy 1, support slots 2, armour 2, short range range 2, attack slots 2, short range damage 2, medium range damage 2, medium range range 2 |
| purerace_t2 | Nightjar | Ringburst 1, Scatterjack 2, Buzzline 1, Needle 2, Ringburst 2 | Kicker 2, Towline 1 | max energy 1, short range range 2, attack slots 2, short range damage 2, medium range damage 2, medium range range 2 |
| purerace_t3 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 3, Thumper 2 | Shellback 2, Towline 1, Static 1 | max energy 2, armour 3, medium range damage 3, medium range range 3 |
| purerace_t3 | Nightjar | Ringburst 1, Scatterjack 3, Buzzline 1, Needle 2, Ringburst 2 | Kicker 2, Towline 1 | short range range 3, attack slots 3, short range damage 3 |
| race_aggressive_t1_intro | Ironhorn | Popper 1, Thumper 1, Rattlebox 1, Doorknocker 1 | Shellback 1, Towline 1 | rival energy handicap 2, armour 1, medium range range 1, attack slots 1, short range range 1, short range damage 1 |
| race_aggressive_t1_intro | Nightjar | Popper 1, Ringburst 1, Buzzline 1, Scatterjack 1 | Kicker 1, Towline 1 | rival energy handicap 2, armour 1, medium range range 1, attack slots 1, area range 1, short range range 1, short range damage 1 |
| race_aggressive_t2 | Ironhorn | Thumper 1, Rattlebox 2, Doorknocker 1 | Shellback 2, Towline 1 | support slots 2, max energy 2, armour 2, medium range range 2, attack slots 2, short range range 2, short range damage 2 |
| race_aggressive_t2 | Nightjar | Ringburst 1, Buzzline 1, Ringburst 2, Scatterjack 2 | Kicker 2, Towline 1 | medium range range 2, attack slots 2, area range 2, short range range 2, short range damage 2 |
| race_defensive_t1 | Ironhorn | Popper 1, Thumper 1, Doorknocker 1 | Towline 1, Static 1, Shellback 1 | armour 1, support slots 1, attack slots 1, short range range 1, short range damage 1, medium range range 1, medium range damage 1 |
| race_defensive_t1 | Nightjar | Popper 1, Ringburst 1, Scatterjack 1 | Towline 1, Kicker 1 | armour 1, support slots 1, attack slots 1, short range range 1, short range damage 1, medium range range 1, medium range damage 1 |
| race_defensive_t2 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 2 | Towline 1, Static 1, Shellback 2 | max energy 1, armour 2, support slots 2, attack slots 2, short range range 2, short range damage 2, medium range range 2, medium range damage 2 |
| race_defensive_t2 | Nightjar | Ringburst 1, Ringburst 2, Scatterjack 2, Buzzline 1 | Towline 1, Kicker 2 | max energy 1, attack slots 2, short range range 2, short range damage 2, medium range range 2, medium range damage 2 |
| race_defensive_t3 | Ironhorn | Thumper 1, Doorknocker 1, Rattlebox 3 | Towline 1, Static 1, Shellback 2 | max energy 2, armour 3, medium range range 3, medium range damage 3 |
| race_defensive_t3 | Nightjar | Ringburst 1, Ringburst 2, Scatterjack 3, Buzzline 1 | Towline 1, Kicker 2 | attack slots 3, short range range 3, short range damage 3 |

`data/loadouts.json` has the same for all 16 normal car models, so a rival is ready for any car you add.

## Weapons and gadgets (`extracted`)

Energy is both health and ammunition: 10 to start, refilling at 1.5 per second. Reach is in metres.

| Car | Name | Kind | Level | Effect | Energy | Reach | Coins |
|---|---|---|---|---|---|---|---|
| Ironhorn | Sleeper | mine | 1 | 5 per hit, slows for 1.2 s | 2 per use, 0.1 per s | 0.15 | 1278 |
| Ironhorn | Sleeper | mine | 2 | 6 per hit, slows for 1.5 s | 2 per use, 0.1 per s | 0.15 | 2318 |
| Ironhorn | Thumper | long range | 1 | 3 per hit, 4 to cars nearby | 1 per use | 2.5 | 2190 |
| Ironhorn | Thumper | long range | 2 | 4 per hit, 6 to cars nearby | 1 per use | 3.5 | 3754 |
| Ironhorn | Rattlebox | medium range | 1 | 3.5 per s | 2 per s | 0.7 | 2150 |
| Ironhorn | Rattlebox | medium range | 2 | 3 per s | 2 per s | 0.7 | 3160 |
| Ironhorn | Rattlebox | medium range | 3 | 3.5 per s | 2 per s | 0.7 | 7170 |
| Ironhorn | Popper | starter short range | 1 | 3 per hit | 1 per use | 0.5 | 1288 |
| Ironhorn | Doorknocker | short range | 1 | 3 per hit | 1 per use | 0.4 | 1140 |
| Ironhorn | Static | scrambler | 1 | 4 per s | 1 per use, 2 per s | 0.35 | 1175 |
| Ironhorn | Shellback | shield | 1 |  | 1.5 per s |  | 1750 |
| Ironhorn | Shellback | shield | 2 | reflects 50% | 1.5 per s |  | 3500 |
| Ironhorn | Tugline | starter tractor | 1 |  | 2.5 per s | 3 | 1000 |
| Ironhorn | Towline | tractor | 1 |  | 2.5 per s | 3 | 1000 |
| Nightjar | Ringburst | area | 1 | 5 per s charged, scrambles for 0.5 s | 3 per s | 0.25 | 1328 |
| Nightjar | Ringburst | area | 2 | 6 per s charged, scrambles for 1 s | 3 per s | 0.25 | 2368 |
| Nightjar | Needle | long range | 1 | 4 per s charged | 3 per s | 3 | 2708 |
| Nightjar | Needle | long range | 2 | 5 per s charged | 3 per s | 3 | 3748 |
| Nightjar | Buzzline | medium range | 1 | 3.5 per s | 2 per s | 0.7 | 2150 |
| Nightjar | Popper | starter short range | 1 | 3 per hit | 1 per use | 0.5 | 1288 |
| Nightjar | Scatterjack | short range | 1 | 3 per hit | 1 per use | 0.4 | 1140 |
| Nightjar | Scatterjack | short range | 2 | 4 per hit | 1 per use | 0.4 | 2204 |
| Nightjar | Scatterjack | short range | 3 | 6 per hit | 1 per use | 0.4 | 6338 |
| Nightjar | Kicker | boost | 1 | +0.6 m/s | 1 per use, 5 per s |  | 1120 |
| Nightjar | Kicker | boost | 2 | +0.7 m/s | 1 per use, 5 per s |  | 2140 |
| Nightjar | Skidstop | brake | 1 |  | 2 per use, 2 per s |  | 1000 |
| Nightjar | Tugline | starter tractor | 1 |  | 2.5 per s | 3 | 1000 |
| Nightjar | Towline | tractor | 1 |  | 2.5 per s | 3 | 1000 |

Weapons for the other car models are in `data/weapons.json`.

## Upgrades (`extracted`)

| Car | Upgrade | Level | Change | Slots | Coins | Worked in old app |
|---|---|---|---|---|---|---|
| Ironhorn | top speed | 1 | +0.15 | 1 | 1320 | yes |
| Ironhorn | lane change speed | 1 | +0.03 | 1 | 270 | no |
| Ironhorn | lane change speed | 2 | +0.06 | 2 | 670 | no |
| Ironhorn | armour | 1 | -10% | 1 | 950 | yes |
| Ironhorn | armour | 2 | -20% | 2 | 2340 | yes |
| Ironhorn | armour | 3 | -30% | 3 | 7200 | yes |
| Ironhorn | max energy | 1 | +3 | 1 | 2630 | yes |
| Ironhorn | max energy | 2 | +6 | 2 | 6660 | yes |
| Ironhorn | max energy | 3 | +9 | 3 | 21060 | yes |
| Ironhorn | energy recharge | 1 | +0.2 | 1 | 2000 | yes |
| Ironhorn | energy recharge | 2 | +0.3 | 2 | 4500 | yes |
| Ironhorn | energy recharge | 3 | +0.4 | 3 | 14400 | yes |
| Ironhorn | support slots | 1 | +1 | 1 | 880 | yes |
| Ironhorn | support slots | 2 | +2 | 2 | 2220 | yes |
| Ironhorn | attack slots | 1 | +1 | 1 | 880 | yes |
| Ironhorn | attack slots | 2 | +2 | 2 | 2220 | yes |
| Ironhorn | short range damage | 1 | +10% | 1 | 880 | yes |
| Ironhorn | short range damage | 2 | +20% | 2 | 2220 | yes |
| Ironhorn | short range range | 1 | +0.05 | 1 | 440 | yes |
| Ironhorn | short range range | 2 | +0.1 | 2 | 1110 | yes |
| Ironhorn | medium range damage | 1 | +10% | 1 | 880 | yes |
| Ironhorn | medium range damage | 2 | +20% | 2 | 2220 | yes |
| Ironhorn | medium range damage | 3 | +30% | 3 | 7020 | yes |
| Ironhorn | medium range range | 1 | +0.05 | 1 | 440 | yes |
| Ironhorn | medium range range | 2 | +0.1 | 2 | 1110 | yes |
| Ironhorn | medium range range | 3 | +0.15 | 3 | 3510 | yes |
| Ironhorn | long range damage | 1 | +10% | 1 | 880 | yes |
| Ironhorn | long range damage | 2 | +20% | 2 | 2220 | yes |
| Ironhorn | mine range | 1 | +0.05 | 1 | 440 | yes |
| Ironhorn | mine range | 2 | +0.1 | 2 | 1110 | yes |
| Nightjar | top speed | 1 | +0.15 | 1 | 1320 | yes |
| Nightjar | top speed | 2 | +0.3 | 2 | 3330 | yes |
| Nightjar | top speed | 3 | +0.45 | 3 | 10530 | yes |
| Nightjar | acceleration | 1 | +0.5 | 1 | 4380 | no |
| Nightjar | acceleration | 2 | +1 | 2 | 11100 | no |
| Nightjar | acceleration | 3 | +1.25 | 3 | 29250 | no |
| Nightjar | lane change speed | 1 | +0.03 | 1 | 270 | no |
| Nightjar | lane change speed | 2 | +0.06 | 2 | 670 | no |
| Nightjar | armour | 1 | -10% | 1 | 950 | yes |
| Nightjar | max energy | 1 | +3 | 1 | 2630 | yes |
| Nightjar | energy recharge | 1 | +0.2 | 1 | 2000 | yes |
| Nightjar | energy recharge | 2 | +0.3 | 2 | 4500 | yes |
| Nightjar | support slots | 1 | +1 | 1 | 880 | yes |
| Nightjar | attack slots | 1 | +1 | 1 | 880 | yes |
| Nightjar | attack slots | 2 | +2 | 2 | 2220 | yes |
| Nightjar | attack slots | 3 | +3 | 3 | 7020 | yes |
| Nightjar | short range damage | 1 | +10% | 1 | 880 | yes |
| Nightjar | short range damage | 2 | +20% | 2 | 2220 | yes |
| Nightjar | short range damage | 3 | +30% | 3 | 7020 | yes |
| Nightjar | short range range | 1 | +0.05 | 1 | 440 | yes |
| Nightjar | short range range | 2 | +0.1 | 2 | 1110 | yes |
| Nightjar | short range range | 3 | +0.15 | 3 | 3510 | yes |
| Nightjar | medium range damage | 1 | +10% | 1 | 880 | yes |
| Nightjar | medium range damage | 2 | +20% | 2 | 2220 | yes |
| Nightjar | medium range range | 1 | +0.05 | 1 | 440 | yes |
| Nightjar | medium range range | 2 | +0.1 | 2 | 1110 | yes |
| Nightjar | long range damage | 1 | +10% | 1 | 880 | yes |
| Nightjar | long range damage | 2 | +20% | 2 | 2220 | yes |
| Nightjar | area range | 1 | +0.05 | 1 | 440 | yes |
| Nightjar | area range | 2 | +0.1 | 2 | 1110 | yes |

Upgrades for the other car models are in `data/upgrades.json`.

## Cars

Every model has its own picture and is recognised over Bluetooth ([how](CARS.md)). Names are suggestions you can change.

### Your two cars (`extracted`)

| Car | Model byte | Default weapon | Default gadget | Weapon slots | Gadget slots |
|---|---|---|---|---|---|
| Ironhorn | 18 | Thumper | Shellback | 1 to 3 | 1 to 3 |
| Nightjar | 19 | Ringburst | Kicker | 1 to 3 | 1 to 3 |

Knocked out for 2.0 s. Upgrade slots: 1, plus 1 per car level. All normal cars have the same speed and energy; they differ in weapons, upgrades and size.

### Models you can add later (`extracted`)

| Model byte | Type | Length x width (mm) | Weapons | Gadgets | In campaign |
|---|---|---|---|---|---|
| 1 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 2 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 3 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 4 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 5 | car | 82 x 45 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 6 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 7 | car | 83 x 44 | area, long range, medium range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 8 | car | 85 x 46 | area, long range, short range | boost, brake, reverse, shield, tractor | yes |
| 9 | car | 86 x 44 | long range, medium range, mine | boost, brake, reverse, shield, tractor | yes |
| 10 | car | 83 x 44 | area, long range, medium range, mine | boost, reverse, tractor | yes |
| 11 | car | 82 x 45 | area, medium range, mine, short range | brake, shield, tractor | yes |
| 12 | car | 85 x 46 | area, long range, mine | boost, brake, reverse, scrambler, shield, tractor | yes |
| 14 | car | 88 x 49 | area, long range, mine, short range | brake, shield, tractor | yes |
| 15 | big truck | 90 x 43 | long range, medium range, short range | snare | not yet |
| 16 | big truck | 94 x 46 | ram | area, mine, short range | not yet |
| 17 | big truck | 94 x 46 | ram | area, mine, short range | not yet |
| 20 | car | 82 x 45 | area, medium range, mine, short range | brake, shield, tractor | yes |

### Top speed by tier (m/s, `extracted`)

| Mode | Bronze | Silver | Gold |
|---|---|---|---|
| Race | 1.5 | 1.7 | 1.9 |
| Battle | 1.4 | 1.5 | 1.6 |
| Battle Race | 1.4 | 1.5 | 1.6 |

## Coins for a match against one rival (`extracted`)

| Car level | Win | Lose |
|---|---|---|
| 1 | 500 to 603 | 250 to 302 |
| 2 | 502 to 609 | 251 to 306 |
| 3 | 506 to 618 | 254 to 313 |
| 4 | 512 to 630 | 259 to 322 |
| 5 | 520 to 645 | 266 to 333 |
| 6 | 530 to 663 | 274 to 346 |
| 7 | 542 to 684 | 283 to 361 |
| 8 | 556 to 708 | 294 to 379 |
| 9 | 572 to 735 | 307 to 399 |
| 10 | 590 to 765 | 322 to 421 |
| 11 | 610 to 798 | 338 to 445 |
| 12 | 632 to 834 | 355 to 471 |
| 13 | 656 to 873 | 374 to 500 |
| 14 | 682 to 915 | 395 to 531 |
| 15 | 710 to 960 | 418 to 564 |
| 16 | 740 to 1008 | 442 to 599 |
| 17 | 772 to 1059 | 467 to 636 |
| 18 | 806 to 1113 | 494 to 676 |
| 19 | 842 to 1170 | 523 to 718 |
| 20 | 880 to 1230 | 554 to 762 |
| 21+ | 920 to 1293 | 586 to 808 |

## Experience and car levels (`extracted`)

A car starts at level 0 with one place for upgrades. Each level adds one.

| Car level | Points for a win | Points for a loss | Points in all for the next level |
|---|---|---|---|
| 1 | 100 to 103 | 80 to 81 | 250 |
| 2 | 102 to 110 | 81 to 85 | 500 |
| 3 | 108 to 121 | 84 to 90 | 900 |
| 4 | 116 to 135 | 89 to 98 | 1500 |
| 5 | 128 to 152 | 96 to 107 | 2350 |
| 6 | 142 to 173 | 104 to 117 | 3500 |
| 7 | 158 to 198 | 113 to 130 | 5000 |
| 8 | 178 to 226 | 124 to 144 | 6900 |
| 9 | 200 to 257 | 137 to 161 | 9250 |
| 10 | 226 to 292 | 152 to 179 | 12100 |
| 11 | 254 to 331 | 168 to 198 | 15500 |
| 12 | 284 to 373 | 185 to 220 | 19500 |
| 13 | 318 to 418 | 204 to 243 | 24150 |
| 14 | 354 to 467 | 225 to 269 | 29500 |
| 15 | 394 to 520 | 248 to 296 | 35600 |
| 16 | 436 to 576 | 272 to 324 | 42500 |
| 17 | 480 to 635 | 297 to 355 | 50250 |
| 18 | 528 to 698 | 324 to 387 | 58900 |
| 19 | 578 to 765 | 353 to 422 | 68500 |
| 20 | 632 to 835 | 384 to 458 |  |

## The speed strip: Shock Strip

| Rule | Value | Label |
|---|---|---|
| What it does | Every opponent near the car that crossed is knocked out at once | extracted |
| Changes the crossing car's speed | No | extracted |
| Reach | 0.56 m long, 0.2 m to each side | extracted |
| Cooldown | 1 s | extracted |
| Protected after a hit | 3 s | extracted |
| Who is protected | The car that was hit | estimated |
| Protection starts | When the hit car drives again. Counted from the hit itself, two cars on a short track knock each other out on every lap. | estimated |
| Set off by a car that is knocked out and still rolling | No | estimated |
| Counts as a knockout in Battle | Yes | estimated |
| Unlock | None: on from the first race (your requirement) | your requirement |

## Track layouts

Read each shape from the start piece in the driving direction: S straight, L left curve, R right curve. The speed strip can replace any straight except the start piece. For The Kink, the old app does not show which straight is the start.

| Layout | Shape | Curves | Straights + start | Size in m (approx.) | Goals | Label |
|---|---|---|---|---|---|---|
| Four Corners | SRSRSRSR | 4 | 3 + 1 | 1.3 x 1.3 | 3 | `extracted` |
| Long Oval | SSRRSSRR | 4 | 3 + 1 | 1.86 x 0.74 | 3 | `extracted` |
| Pretzel | SLLLSRRR | 6 | 1 + 1 | 1.3 x 1.3 | 5 | `extracted` |
| Dogleg | SSLSLSLRLL | 6 | 3 + 1 | 1.86 x 1.3 | 5 | `extracted` |
| Big Eight | SLLSSRRRSL | 6 | 3 + 1 | 1.86 x 1.3 | 7 | `extracted` |
| The Kink | SSRRSLRRSR | 6 | 3 + 1 | 1.86 x 1.3 | 3 | `extracted` |
| Pocket | SLLSLL | 4 | 1 + 1 | 1.3 x 0.74 | 2 | `extracted` |
| Cornercutter | SRRLRRSR | 6 | 1 + 1 | 1.3 x 1.3 | 1 | `extracted` |

## More shapes to build

Not from the old app: shapes for the parts of both boxes together, shown in the game under Track, Shapes to build. Parts per box: from the published box contents (6 curves; 4 straights with the start piece and the strip; 2 risers). One real scan used exactly that many. Rails: 12 in the box with the strip, none listed for the starter kit. Where they fit is not documented; "rails" lists the places that need them most (estimated). Two risers per bridge, one under each end of the raised straight: estimated from the box, which has two and allows one crossing. Only one start piece per track: the game counts laps on it, so both boxes give 7 straights, not 8.

| Shape | Road | Curves | Straights with start | Risers | Size in m | Label |
|---|---|---|---|---|---|---|
| Broken Eight | SLLSLSRSRRSS | 6 | 6 | 2 | 2.45 x 1.33 | `estimated` |
| Elbow Drop | SLLSSRSRRSSL | 6 | 6 | 2 | 1.89 x 1.89 | `estimated` |
| Double Knot | SLSRRRSLSRRR | 8 | 4 | 4 | 1.89 x 1.89 | `estimated` |
| Shackles | SSLLLSRSRSLLLS | 8 | 6 | 4 | 2.45 x 1.33 | `estimated` |
| Longhorn | SLLLSSRRSSLLLS | 8 | 6 | 4 | 1.89 x 1.89 | `estimated` |
| Chain Gang | SLSRRRSSLSRRRS | 8 | 6 | 4 | 2.45 x 1.89 | `estimated` |
| Snake Pit | SLSLLRSLRRSRSRSL | 10 | 6 | 2 | 2.45 x 1.33 | `estimated` |
| Pile-Up | SSLLLSLRRSSLLLSLRR | 12 | 6 | 4 | 2.45 x 1.89 | `estimated` |
| Goggles | SSLLLSRLRRLRSLLLSS | 12 | 6 | 4 | 3.01 x 1.89 | `estimated` |
| Ram Horns | SRRLSLLLSSLLLSLRRS | 12 | 6 | 4 | 1.89 x 1.89 | `estimated` |
| Horseshoe | SLSLLRRLLSLS | 8 | 4 | none | 1.89 x 1.33 | `estimated` |
| Fork | SLSSLLRRLLSSLS | 8 | 6 | none | 1.89 x 1.89 | `estimated` |
| Lightning | SLSRLLSSLSRLLS | 8 | 6 | none | 2.45 x 1.89 | `estimated` |
| Dog Bone | SLLRRLLSSLLRRLLS | 12 | 4 | none | 1.89 x 1.89 | `estimated` |
| Wrench | SRLSLLRRLLSLRSLL | 12 | 4 | none | 2.45 x 1.89 | `estimated` |
| Fang | SLLRRLLSSLRLLRLS | 12 | 4 | none | 2.45 x 1.89 | `estimated` |
| Girder | SLLRSRLLSSLLRSRLLS | 12 | 6 | none | 2.45 x 1.89 | `estimated` |
| Stronghold | SSLSLLRRLLRRLLSLSS | 12 | 6 | none | 3.01 x 1.33 | `estimated` |
| Hourglass | SLSLRRLLSSLLRRLSLS | 12 | 6 | none | 2.45 x 1.89 | `estimated` |
| Bat Wing | SRLRRLRSSRRSLLSRRS | 12 | 6 | none | 2.45 x 1.89 | `estimated` |
