# Crashborn on one page

**You are Dent, a crash test dummy.** You were driven into fifteen walls. Before the sixteenth somebody cancelled the test, tied a scarf round your neck and locked the lab. Years later you hear engines that never hit anything, and you tear your belt. Nine rivals stand between you and the keys, and behind one locked door eleven others are still sitting in their seats.

**The cars are real.** You steer a real car on your own track with your phone. The phone drives the rival's car against you. Without cars, practice mode plays the same game with simulated ones.

## How you play

1. **Garage:** connect your cars. New cars join by scanning, and each shows its own picture and battery level.
2. **Track:** the cars drive round once or twice and draw the map, with the Shock Strip on it. **Shapes to build** suggests tracks for the parts of both boxes, bridges included.
3. **Campaign:** race one rival at a time. Each has three levels (Bronze, Silver, Gold) with three goals each, 81 in all. Every goal earns a star and coins, and stars open the next match. Your own track is enough to open every match; 29 of the 81 stars need a set layout.
4. **Workshop:** spend coins on weapons, gadgets and upgrades for each car. Every match makes the car more experienced, and each level gives one more place for an upgrade. The first win of each match also opens a prize box.
5. **Quick race:** pick the kind of match, the length, how hard the rivals drive, and up to three rivals to meet, one for each car set to **Rival**. If you pick fewer than there are cars, others come along. The first three rivals are always open here, the rest once you can meet them in the campaign. The page remembers what you chose. With **Two players** a second person drives too, see below.
6. **Story:** short comic scenes between the matches, a file on every rival that grows as you beat them, and fifteen marks to earn by driving in a certain way. All of it can be read again. The whole script, with spoilers, is in [STORY.md](STORY.md).

| Match | You win by | Weapons |
|---|---|---|
| Race | Finishing the laps first | No |
| Battle Race | Finishing the laps first | Yes |
| Battle | Most knockouts | Yes |
| Derby | Being the last car still running | No. **Ram** and **Turn** instead |

**The derby** is only in **Quick race** and is not from the old game. A hit from behind costs the car in front the most, a head-on crash hurts both, and a hit during **Ram** hurts more. Nothing heals, and a damaged car gets slower and its headlights flicker. A wreck rolls to the side of the road and stays there as an obstacle. Whoever has not hit anybody for 20 seconds loses health until the next hit, as in a real derby. The numbers are in `data/derby.json`, all estimated.

Left thumb: speed and lanes. Right thumb: weapons and gadgets, up to three of each. A Pro Controller works too, also in the menus. Joy-Cons and other controllers are built in, but nobody has tried one yet. Crossing the Shock Strip stuns a rival right beside you and never changes your own speed.

**Two players** share one phone in a quick race of any kind, alone or with up to two rivals. Player 1 has the touchscreen, Player 2 a controller; with two controllers each has one, and one that drops out comes back to the same person. Without a controller Player 2's car stops. You choose whether both drive with what is fitted in the workshop or with cars as they come out of the box. The score between the two is kept on the phone. Such a race pays no coins, points, stars or marks and does not count against the rivals, so nobody can win those for somebody else.

## What comes from the old game

The rules, goals, rival order, loadouts, weapon numbers, coins and unlocks, listed in [SPEC.md](SPEC.md) with the source of each. The characters, names, story, art, sound and dialogue are all new. The fifteen marks are new too. They pay nothing and open nothing but story pages.

**Where the difficulty differs.** The original's rivals stop getting harder half way: a simulated player with a typical car lost as few races at the end as at the start. So ours learn as you go. The later the match, the closer a rival drives to the top speed, the surer it takes the inside of a curve, the faster it thinks and shoots, and the less it waits for you when it leads. In the last battles its hits also hurt more. It never gets a faster car than yours. The first match is exactly the original's, and matches that were already hard were left alone. All of this is in `data/climb.json`; with every step at 0 the original is back. The strengths are fitted by simulation, not yet by real races.

## What works now, and what comes next

| | This version (0.6.11) | Next |
|---|---|---|
| Campaign | All nine rivals, 27 matches, 81 goals. Rivals get tougher all the way to the end | Checking the climb in real races |
| After a race | Also after one you stop early: every car on the track drives back slowly and lines up behind the starting line, two side by side. **Stop them** halts them. A car that is off the track or not connected stays put, and leaving the game stops them all on the spot. For the first second the results page takes no taps, so a late shot cannot stop the cars. It works with real cars | Seeing how neatly they line up |
| Garage | Connect, scan in, battery in percent with charging time and wear, silent cars named, speed setting, workshop | |
| Seats | Four cars race. One that is switched off, or whose battery is low or worn, gives its seat to a good one that would only watch, unless you chose it yourself. In the campaign the rival takes the car that a star you still need asks for, else its favourite, else the truck | Trying it with five real cars |
| Quick race | Up to three rivals, each with a face, a car and a record of who finished in front. One speaks at a time, and none turns into the lane of a rival right beside it | Racing four real cars |
| Two players | On one phone, in every kind of quick race, tried with practice cars and pretend controllers | A real race for two, then two phones that talk over Bluetooth, each with its own driver |
| Derby | Two to four cars, short, normal or long. Cars slow down just before they touch, so the crash is big in the game and small on the table. A car that does not turn round on command is noticed, and its Turn button goes off. Real cars do turn round. One that was told twice within 53 ms turned only once, so the game now waits a second between two turns | How the hits feel, and more than one rival |
| Practice | Four simulated cars | |
| Closing the game | Swiping it away stops the cars, says goodbye to each and ends the connection. Opening it again brings them back. Behind another app or with the phone locked it keeps them for ten minutes and then lets go in the same way; back on the screen it calls them again, also if Android has closed the game in the meantime | Seeing the ten minutes with real cars |
| Car lights | Headlights and tail light from the countdown to the finish, brighter tail light while braking, headlights that flash with a shot, and a light on top for the team colour, hits, shield, boost, the strip, the last lap and the win. A switch in the Garage turns them off. The patterns are my own (`game/Lights.kt`) | Judging them on real cars: they have only been tested as messages |
| Story | Six chapters, 27 rival scenes, eleven scenes about the cars, an ending and an epilogue; 159 comic pictures. Ironhorn is Dent's own. A car's scenes open when you have finished a match in it and met its people. Redback is in the story without being on the track, and has a second scene for the day the real one connects. The first two real cars that are none of the five get a scene each | Your verdict on it |
| Marks | Fifteen, each with a page of Dent's past | |
| Hero | Still picture on the home, race, story and win screens | |
| Rivals | Juno, Odell, Mags, Ciro and Vesper painted in the hero's style, the other four as figures in shadow. 297 lines: they remember the last race and react to lead changes and the strip | Paint the other four |
| Weapons | All of them, except the rage moves of the big trucks | Their own pictures |
| Sound | Engines, weapons and laps, made by a script (`tools/make_sounds.py`). Its own page sets the volume of music, effects and voices | |
| Themes | Six looks for the whole game, chosen on the home screen: Crash Lab (the first), Neon Night, Dust Devil, Blueprint, Arcade and Toxic Shift. Each changes the colours of every page and place (`ui/Theme.kt`) and brings its own 31 effects, made by `tools/make_theme_sounds.py`. Choosing one starts the music that fits it. Characters, cars and rules stay the same | Judging by eye and ear |
| Music | Ten styles to choose from: metal, rock (the first choice), jazz, classical, hip-hop, ska and reggae, lo-fi, dubstep, hard house, drum and bass. Each has a tune for menus, races and battles, all written for this game and made by `tools/make_music.py` | Listening and tuning by ear |
| Thoughts | Dent has something to think about in a race too: at the start, after a knockout or a pass, near the end and on the results page. In a race a thought waits until the rival has finished, and is dropped if that takes too long | A voice for them |
| Voices | Every line of the nine rivals, and Dent's two at the very end, spoken by [Kokoro](https://github.com/hexgrad/kokoro) on this computer (`tools/voice/record.py`; who sounds how is in `tools/voice/cast.json`). They have their own switch | |

## Look

The hero sets it: worn bone-white shell plates, burnt orange, dark gunmetal, hazard tape and heavy ink outlines.
