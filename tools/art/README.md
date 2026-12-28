# Car pictures

Every car picture in the game is drawn from numbers by the files in this folder, in the same inked comic style as the characters. No photos, models or online services are used.

- Draw everything again (about two minutes): `python tools/art/render.py`
- Draw one car: `python tools/art/render.py car_model_08`
- Quick rough look, with one contact sheet, into another folder: `python tools/art/render.py --draft some/folder car_truck`
- Find the lamps again after changing a car (needs scipy too): `python tools/art/render.py --lamps`. It writes `lamps` in `data/car_art.json` as [x, y, radius, colour], as fractions of each picture, and draws no pictures.

It needs Python with numpy, Pillow and OpenCV, plus Chrome or Edge and a graphics card. The script opens a hidden browser window with an empty profile, lets it draw on this computer only, saves the pictures to `app/src/main/assets/cars`, and closes it.

- `cars.js`: the shape, parts and paint of each car. Sizes are in centimetres: x is forward, y is up, z is sideways. To add a car, copy an entry of a similar shape, change it, and add the same id to `data/cars.json` and `data/car_art.json`.
- `core.glsl`: shape helpers, wheels, and the comic look: flat light and shadow, brush hatching, shine, scratches and dust.
- `ink.py`: the black ink lines round every shape, then the final size. `render.py` runs it by itself.
- `page.html`: camera angles and picture sizes.
