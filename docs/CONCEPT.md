# Crashborn on one page

**You are Tally, a crash test dummy.** You were driven into fifteen walls. Before the sixteenth somebody cancelled the test, tied a scarf round your neck and locked the lab. Years later you hear engines that never hit anything, and you tear your belt. Nine rivals stand between you and the keys, and behind one locked door eleven others are still sitting in their seats.

**The cars are real.** You steer a real car on your own track with your phone. The phone drives the rival's car against you. Without cars, practice mode plays the same game with simulated ones.

## How you play

1. **Garage:** connect your cars. New cars join by scanning, and each shows its own picture and battery level.
2. **Track:** the cars drive round once or twice and draw the map, with the Shock Strip on it. **Shapes to build** suggests tracks for the parts of both boxes, bridges included.
3. **Campaign:** race one rival at a time. Each has three levels (Bronze, Silver, Gold) with three goals each, 81 in all. Every goal earns a star and coins, and stars open the next match. Your own track is enough to open every match; 29 of the 81 stars need a set layout.
4. **Workshop:** spend coins on weapons, gadgets and upgrades for each car. Every match makes the car more experienced, and each level gives one more place for an upgrade. The first win of each match also opens a prize box.
5. **Quick race:** pick the kind of match, the length, how hard the rival drives, and which of the rivals you have met sits in the other car.
6. **Story:** short comic scenes between the matches, a file on every rival that grows as you beat them, and fifteen marks to earn by driving in a certain way. All of it can be read again. The whole script, with spoilers, is in [STORY.md](STORY.md).

| Match | You win by | Weapons |
|---|---|---|
| Race | Finishing the laps first | No |
| Battle Race | Finishing the laps first | Yes |
| Battle | Most knockouts | Yes |

Left thumb: speed and lanes. Right thumb: weapons and gadgets, up to three of each. A Pro Controller, a pair of Joy-Cons or another controller works too, also in the menus. Crossing the Shock Strip stuns a rival right beside you and never changes your own speed.

## What comes from the old game

The rules, goals, rival order, loadouts, weapon numbers, coins and unlocks, listed in [SPEC.md](SPEC.md) with the source of each. The characters, names, story, art, sound and dialogue are all new. The fifteen marks are new too. They pay nothing and open nothing but story pages, so the campaign stays as hard as the original.

## What works now, and what comes next

| | This version (0.6.1) | Next |
|---|---|---|
| Campaign | All nine rivals, 27 matches, 81 goals | Tuning against the original on the tablet |
| Garage | Connect, scan in, battery in percent with charging time and wear, silent cars named, speed setting, workshop | |
| Story | Six chapters, 27 rival scenes, an ending and an epilogue; 111 comic pictures | Your verdict on it |
| Marks | Fifteen, each with a page of Tally's past | |
| Hero | Still picture on the home, race, story and win screens | |
| Rivals | Juno, Odell and Mags painted in the hero's style, the other six as figures in shadow. 297 lines: they remember the last race and react to lead changes and the strip | Paint the other six |
| Weapons | All of them, except the rage moves of the big trucks | Their own pictures |
| Sound | Engines, weapons and laps, made by a script (`tools/make_sounds.py`). Its own page sets the volume of music, effects and voices | |
| Themes | Six looks for the whole game, chosen on the home screen: Crash Lab (the first), Neon Night, Dust Devil, Blueprint, Arcade and Toxic Shift. Each changes the colours of every page and place (`ui/Theme.kt`) and brings its own 31 effects, made by `tools/make_theme_sounds.py`. Choosing one starts the music that fits it. Characters, cars and rules stay the same | Judging by eye and ear |
| Music | Ten styles to choose from: metal, rock (the first choice), jazz, classical, hip-hop, ska and reggae, lo-fi, dubstep, hard house, drum and bass. Each has a tune for menus, races and battles, all written for this game and made by `tools/make_music.py` | Listening and tuning by ear |
| Voices | Every line of the nine rivals, and Tally's two at the very end, spoken by [Kokoro](https://github.com/hexgrad/kokoro) on this computer (`tools/voice/record.py`; who sounds how is in `tools/voice/cast.json`). They have their own switch | |

## Look

The hero sets it: worn bone-white shell plates, burnt orange, dark gunmetal, hazard tape and heavy ink outlines.
