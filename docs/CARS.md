# Your cars in the game

**Goal:** the car on the screen looks like the car on your track, and a car you buy later shows up with its own picture by itself.

## How it works

1. Switch the car on and tap **Find cars** in the Garage. If a car you used before does not show up, the Garage names it and shows how to restart it.
2. The phone reads the car's model number over Bluetooth and shows that model's picture, colour, weapons and gadgets.
3. Tap the name to change it. The name stays with that one car. Its level, weapons, gadgets and upgrades belong to the model, so practice cars and real ones share them.

There is nothing to photograph, and the game has no camera permission.

## Which cars it knows

All 19 models in `data/cars.json`. On 26 December 2026 every one of them was still for sale second-hand, and no other compatible model was found. Each has three pictures in `app/src/main/assets/cars/`:

- `_side`: Home and Garage
- `_front`: line-up and results
- `_top`: the car that moves on the track map

Five of them have a suggested name and a place in the story: **Ironhorn** (18, Dent's own), **Nightjar** (19), **Cinder** (9), **Kingfisher** (8) and **Redback** (10). The first two cars you connect that are none of these get a scene each.

The pictures are new artwork in the same inked comic style as the characters, drawn to match each real car's shape and colours. None is copied from the old app, and none carries a logo. How they are made: `tools/art/README.md`.

## Lights

Each car glows in its own colour, taken from its paint. The truck and the muscle car have none bright enough, so they got one: yellow for the truck, violet for the muscle car (`light_colour` in `data/car_art.json`).

| When | Light on top | Headlights and tail light |
|---|---|---|
| Countdown | Swells once a second | Headlights swell, tail light bright |
| Driving | The car's colour | On, tail light dim |
| Braking | | Tail light bright |
| Firing | | Headlights flash |
| Hit | Red | Flicker |
| Knocked out | Off | Slow blinking |
| Shield, boost | Blue, green | Boost: headlights full, tail light pulses |
| Crossing the strip | White flashes | |
| One lap or knockout to go | Swells | |
| Winning | Runs through all colours | Flash in turn for 8 seconds |

**Car lights** in the Garage turns all of it off. Nothing blinks more than three times a second. The public notes for these cars disagree about the two front lights: left and right on some, red and green on others. The patterns work either way, but nobody has looked at them on every car yet.

## Limits

- A car's model number does not say which paint job it has. If two paint jobs share a number, the game shows the common one.
- A model number the game does not know still races. It gets a plain car picture and the first-generation weapons, and the number is written to the log.
- The three big trucks can race, but by the normal cars' rules. Their own rules (more energy, no refill, a rage meter) are not built, and the campaign does not need them.
