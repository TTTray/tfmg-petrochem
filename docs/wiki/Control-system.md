# Control system (DCS)

![The plant page](img/plant.webp)

1. Place a **Control Computer**. It gives you a 4-digit **plant code**.
2. **Sneak + click** a motor, pump, tap, Tank Transmitter, flare, flow meter, pressure gauge, valve, big unit, rotary table, wellhead, dock of Ports & Freight, power pylon, feeder breaker, gauge or switch of Power Grid, control redstone box or pipeline terminal **with empty hands**.
   Type the code and a tag such as `TK-1`. No transmitters, any distance, any dimension. Create's and TFMG's fluid tanks work too.
   A tank is linked through a **Tank Transmitter** on its side; sneaking up to a tank itself does nothing. A **Control Box** gives and reads redstone: put it next to a Clutch or Gearshift of Create to switch those.
   **A rule without writing:** on the PLANT page click a device, **Make a rule**, then click what should be switched. A card shows the rule as a sentence: when TK-1 is above 90, M-2 on, and off again below 75, with an alarm if you like. *Add rule and run*, done.
   **Groups:** *Group* puts a device into a part of the plant, such as Crude or Tank farm. Over the plan there is a button for each, so a large plant can be looked at one part at a time. Devices snap to a grid when they are dragged. NO FLOW means open or running, and still nothing comes through.
3. Click the computer, a **Control Desk** or a wall of **LCD Panels** (they join up like display boards; wrench = next page).

- A **Control Tablet** is the control room in your hand. Click a computer or screen with it once, then use it anywhere, in any dimension (config `tabletRange`).
- **PLANT**: every device with its reading. Drag them where you want them, draw pipes between them, click one to start, stop or set it.
- **START**: what is linked, what is still missing and what to do next. A new plant opens on it, and a click on a line goes to the right page.
- **FARM**: tank farm and pipelines, see below. **POWER**: batteries, power lines and motors, and what happens when power is short, see below.
- **TRENDS** (30 minutes), **ALARMS** (three priorities, acknowledge), **LOG** (who or what changed something), **SETUP** (players who may change things).
- **BLOCKS** and **SCRIPT** are the same program: drag blocks together, or type and paste text. *Dry run* tells what would happen without doing it.
- The red button (window or desk) is the **emergency stop**: motors and pumps first, then taps and lines, then flares burn off what is left. It
  stays stopped until somebody presses *Reset stop*. Anybody can press the button on a desk.
- The program runs with nobody near. A device that is not loaded shows its last value in gray; orders wait for it, rules that need it do
  nothing and a NO SIGNAL alarm comes. Pipelines always answer.

```
rule "Base tank full"
  when TK-3 > 90 for 3s
  alarm high "TK-3 at {TK-3.level}%"
  set TP-1.amount 0
end

interlock "TK-1 empty"
  when TK-1 < 5
  block M-101
end

hold FT-1.flow at 800 with M-101.speed from 64 to 256
```

Big units, with a sequence that brings up a cracking line and one rule that saves it:

```
sequence "Start cracking"
  set CT-1 on
  set QT-1 on
  wait until QT-1.cooling > 50
  set CF-1.limit 40
  set CF-1 on
  wait until CF-1.heat > 95
  ramp CF-1.limit to 100 over 60s
end

rule "Quench is full"
  when QT-1.full > 90
  set CF-1.limit 25
end
```

**Write it for me**, on the BLOCKS and SCRIPT pages, adds a start-up, a shutdown and alarms for everything that is linked. Keep the suggested tags (`CF-1`, `QT-1`, `C-1`), it tells units apart by them.

A startup and a shutdown, as two buttons on the PLANT page:

```
sequence "Start up"
  announce "Starting up, stand clear"
  set PL-1 on
  wait 5s
  set M-101 on
  ramp M-101.speed to 200 over 60s
end

sequence "Shut down"
  ramp M-101.speed to 0 over 20s
  set M-101 off
  wait until P-101.flow < 5
  set PL-1 off
end
```

The emergency stop cancels every sequence.

| Line | Does |
|---|---|
| `rule "name"` ... `end` | `when X`, `when X for 5s` or `every 10s` first, then what to do, in order |
| `interlock "why"` ... `end` | `when X`, then `block TAG`: keeps it stopped and shows why |
| `hold X at 60 with TAG.speed from 0 to 256` | automatic control. `from 256 to 0` if more speed makes X fall |
| `sequence "name"` ... `end` | steps in order, without a `when`. It gets a button on the PLANT page: click to start, click again to cancel. The button counts the steps. |
| `start "name"` | starts a sequence from a rule or another sequence |
| `fill TK-1 TK-2 through V-1 V-2 up to 95` | tank farm: fills one tank after the other. Each tank has its own valve, tap, pump or motor. A full one is topped up once it is 5 % lower. |
| `empty TK-1 TK-2 through V-1 V-2 down to 5` | the same the other way around |
| `if X` ... `else` ... `end`, `repeat 3` ... `end` | |
| `set TAG on`, `set TAG.speed 128`, `set $name $name + 1` | `$name` is a number the plant remembers |
| `ramp TAG.speed to 200 over 30s`, `wait 10s`, `wait until X` | |
| `alarm low/high/critical "text"`, `log "text"`, `shutdown "why"`, `# note` | `{TK-1.level}` in a text is filled in |

`X` can use `+ - * / < > <= >= = != and or not ( )`, `min max abs round`, `signal(TAG)`, `age(TAG)` and `hour` (0 to 24, by the sun).
Setting something by hand puts it on MANUAL, the program leaves it alone until you press AUTO. Operators can move programs in and out of
files: `/tfmgpetro dcs list`, `export <code>`, `import <code>`, `reload` (`<world>/tfmgpetro/dcs/<code>.txt`; a file with a mistake changes nothing).

### Code: Lua from CC: Tweaked and Gadgets & Gizmos

With **CC: Tweaked** installed the Control Computer is a peripheral called `control_room`. Put a computer, a turtle or an **Advanced Control Computer** of Gadgets & Gizmos next to it, or join them with wired modems.

Every CC computer knows the command **`dcs`** (`help dcs` tells more):

| Command | What it does |
|---|---|
| `dcs show` | the whole plant, live, on a monitor if there is one |
| `dcs list`, `dcs read TK-1` | devices and readings |
| `dcs set M-1 128`, `dcs set M-1 off` | set something |
| `dcs start Start up`, `dcs alarms`, `dcs stop` | sequences, alarms, emergency stop |
| `dcs save plan.txt`, `dcs load plan.txt` | the plant's own program as a file, to `edit` or to share |

In your own programs:

```lua
local room = peripheral.find("control_room")
while true do
  local level = room.read("TK-1")          -- the main reading, or read("TK-1", "amount")
  if level and level > 90 then
    local ok, why = room.off("M-1")        -- false and why, if an interlock or the emergency stop is against it
    if not ok then print(why) end
  end
  room.share("PC-1", level or 0)           -- a number of your own; rules in the SCRIPT page can use PC-1
  sleep(1)
end
```

- **Look:** `devices()`, `device(tag)`, `read(tag, [reading])`, `history(tag)`, `alarms()`, `sequences()`, `getLog()`, `isStopped()`, `getName()`, `getCode()`, `canControl()`
- **Do:** `write(tag, value)` or `write(tag, setting, value)`, `on(tag)`, `off(tag)`, `start(sequence)`, `cancel(sequence)`, `raise(text, [1 to 3])`, `clear(text)`, `acknowledge()`, `announce(text)`, `log(text)`, `emergencyStop([reason])`
- **The plant's own program:** `getProgram()` gives text, whether it runs, and its error; `setProgram(text, [run])` changes nothing if there is a mistake in it; `tryProgram(text)` is the dry run
- **Shared values:** `share("PC-1", 5)` makes a device `PC-1` on the PLANT page. Rules read it (`when PC-1 > 4`) and set it (`set PC-2 7`), your code reads it back with `read("PC-2")`. Up to 64
- **Events:** `dcs_alarm` (side, priority, text, by), `dcs_alarm_over` (side, text, by), `dcs_set` (side, tag, setting, value), `dcs_stop` (side, reason, who), `dcs_reset` (side, who)

Code works like the plant's own program: it cannot touch what is on manual, get past an interlock or start anything after an emergency stop, and only a person can reset that. A **Control Desk** or an **LCD Panel** is a `control_room` as well, but only for looking. Every call takes one game tick, so ask for `devices()` once instead of reading twenty tags.

### Live link: an assistant outside the game

**SETUP > Live link** puts the plant into files, so that something outside the game, an AI assistant like Claude for example, can watch it and steer it while it runs. It is off until somebody who may change the plant switches it on. Whoever can write into the world folder can then do what the owner can do, taking back an emergency stop included.

In `<world>/tfmgpetro/live/<code>/`:

| File | |
|---|---|
| `status.json` | written every second: readings, alarms, sequences, log |
| `program.txt` | the plant's program. Save it, and it runs within a second; with a mistake in it nothing changes, and `status.json` says which line |
| `do.txt` | orders, one a line. It vanishes when they are done |
| `done.txt` | what came of each order |

Orders: `set M-1.speed 128`, `on M-1`, `off M-1`, `auto M-1`, `manual M-1`, `start Start up`, `cancel Start up`, `stop why`, `reset`, `ack`, `raise 2 text`, `clear text`, `say text`, `log text`, `share PC-1 5`, `run`, `halt`, `try`, `name New name`, `scan 24` (what stands near the computer and is not linked yet), `link TK-1 100 64 -20`, `unlink TK-1`.

`tools/dcs_live.py` does all of this from a command line: `dcs_live.py <world> <code> show`, `watch`, `do "set M-1 128"`, `load program.txt`, `log`.

## Big units on the screen

![The start page of a new plant](img/dcs_start.webp)

![A cracking plant: furnace, exchanger, quench tower, columns, cooling tower and chiller](img/dcs_units.webp)

![A program from the button Write it for me, as blocks](img/dcs_writer.webp)


## The program window

![Sequences as buttons, with the step they are at](img/sequences.webp)

![The program as blocks](img/blocks.webp)

![The same program as text](img/script.webp)
