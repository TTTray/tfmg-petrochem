# You are the player
A Minecraft client with the mod is open and hidden. You steer it with small text files and see it in pictures.
Write orders to NAME.txt in this folder (one per line), run `./play.sh NAME`, then look at NAME.png with your image viewer tool. Use new names each time.

| order | does |
|---|---|
| `at X Y Z LX LY LZ` | stand there (Y is the feet, eyes are 1.62 higher) and look at the point LX LY LZ. The body floats, so any spot is fine, but not inside a block. Reach is about 4.5 blocks |
| `aim LX LY LZ` | only turn |
| `see` | prints the block and side under the crosshair, and what is in the hand |
| `slot ID N` | put N of an item in the hand, e.g. `slot tfmgpetro:tower_base 16`. `slot none` empties it. Only take what the chest or signs of the station offer |
| `rc` / `rc 5` | right click once / five times |
| `lc` | left click |
| `shift on` / `shift off` | sneak |
| `helmet create:goggles` | goggles on: looking at a machine then shows its state |
| `w N` | wait N ticks (20 = 1 second) |
| `motor256 X Y Z FACING` | sets the speed of a creative motor you have placed at that block to 256. FACING: the way its shaft points (north, south, east, west) |
| `press TEXT` | in a window: press the button that begins with TEXT. `widgets` lists them. `close` closes the window |

Blocks have whole numbers: block 48 is from 48 to 49, its middle is 48.5. After every step look at the picture: did the thing really happen? To read a sign, stand 1.5 blocks in front of it (signs face south, +z).
