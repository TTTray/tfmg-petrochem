# TFMG: Petrochemical Works 0.8 game plan
Status: ALL pieces DONE (0.8.10, Dec 23); 0.9.1 = 0.9.0 together with the 0.8.19 and 0.8.20 lag work; 0.9.0 = DCS sequences (Script.Kind SEQUENCE/START, buttons on PLANT), tank farm lines FILL/EMPTY, Pipe Label (InstrumentKind.LABEL, PipelineData.Reading.way); 0.8.20 = TFMG's steel tank with less work (mixin/SteelTankMixin, TankPartRenderMixin, tank/SteelTankSelfTest; skipping ticks of settled blocks was tried and gave nothing); 0.8.19 = lag check (lagsrc/, lagrig.py, lag.sh): loading arm and pump parts through Flywheel (client/Moving.java; `_far` models without it), screen walls keep their picture, goggle numbers only to players within 16 blocks (Near.java); 0.8.18 = Ponder scenes for every block (client/PartScenes.java, sets built in game by steps_ponder.py + @save), survival recipes (steel mechanism only in 6 one-off blocks, tools/recipe_costs.py), wiki (tools/gen_wiki.py -> docs/wiki), tank fluid and motor display now draw in Ponder; 0.8.17 = loading arm is a kinetic block (small cogwheel, 8 SU/RPM, pace() = RPM/64), foot = create:block/mechanical_arm/block + cog, column turns with the arm; 0.8.16 = loading arm rebuilt: girder fork booms, pins, weights, Create/TFMG textures by reference (beam(), hub(), strip() in plant_models.py; preview.py shows them with REF=<assets folder>); 0.8.15 = loading arm serves Sable ships through ports (arm/Ports.java, companion library by reflection, tag loading_ports), tested with real Sable 2.0.7 + Aeronautics 1.3.3 (ship8.sh, steps_ship.py, w4 rig); 0.8.14 = all other dyeable parts wear TFMG steel when undyed (steeled() in plant_models.py makes <model>_steel, undyed_steel() in gen_data.py picks it for color 0; flanges always TFMG steel); 0.8.13 = pipe wears TFMG's own textures by reference (tfmg:block/steel_pipes, steel_glass_fluid_pipe; tf() in plant_models.py; never copy the files, TFMG art is ARR); 0.8.12 = pipe reworked after owner feedback (0.8.11 looked off): Create-style shading (one shine per side, no ribs), neutral steel, bolted joint every 4th block, hex bolts/nuts, checked next to create/tfmg pipes; 0.8.11 = first new pipe look, owner's choice of designs 4 + 6 (scene6.py): dark ribbed steel, thick bolted flanges at every second joint, dye only on bands (client/PipeModel places both by position), undyed parts darkened (PLANT colour), with the pipe placing and dyeing the owner asked for. Next: nothing planned; extras under "Worth adding on the way".
How: models tools/plant_models.py (numpy, no Blender) -> art/plant -> tools/gen_data.py. All parts share one 256 px texture. Never copy TFMG/Create art.
Rules: no ores or world gen, everything automatable, lag friendly, config for every number, TFMG/Create art only referenced, never copied.
Old worlds and lines must keep working. Server and clients update together. Build, self-test and take in-game screenshots after EVERY piece.
Do not install on the server or client and do not push without a yes from the owner.

## 1. New look (0.8.0) - DONE
Notes: pipe has WINDOW state + PipelineWindow block entity only when it is a window; pump has OPEN state; wrench on pump pipe ends reverses, elsewhere opens; wrench in the middle of a straight pipe = window. Undyed is now steel (the pump was blue).
- Pipe: 12-sided, smooth, clamp only at supports, real curved elbow, dyeable. Keep Support values false/true/girder/hanger; also support bends.
- Wrench on a pipe: window on/off (steel ends, glass, fluid inside at mid height). Connecting/disconnecting pipes moves to the pipe's ends.
- Terminal: painted valve body, red handwheel, gauge, status box, oiler.
- Standard pump (now "big pump", keep its ID): round body, oilers, copper lines, gauges, bolts, yellow guards, arrow. Undyed = steel.
- Wrench on top: middle turns to glass, impeller seen spinning. Wrench on the pipe ends: reverse (was: anywhere).
- Models from Blender scripts like tools/pump_blender.py. Design sources: ~/.cache/tfmgpetro-v8/scene3.py (small pump = SIZES["small"], npipe, elbow, nterminal).
## 2. Pumps (0.8.1) at 256 RPM - DONE
| pump | blocks | mB/t | SU (per RPM) | pipeline blocks per pump |
|---|---|---|---|---|
| Utility | 1 | 384 (x3) | 2,048 (8) | no pipelines |
| Boiler feed | 3x1x1 | 640 (x5) | 3,072 (12) | no pipelines; 3 max boilers need 540 |
| Standard | 3x3x2 | 1,024 (x8) | 32,768 (128, was 256) | 750 |
| Large | 5x5x3, shaft at 2nd block, pipes at 1st | 3,072 (x24) | 81,920 (320) | 1,500 |
- pumpsNeeded must sum what each pump covers. Slowest pump still sets the flow.
- Pipe limit is ~2,000 mB/t now (PER_BLOCK 1000 mB x 40 blocks/s; BUFFER 64,000 per second = 3,200/t). Raise both above 3,072.
- Config key renamed to suPerRpm, so servers with the old stressImpact = 256 get 128 by themselves.
- Measured in game with Create pipes: utility 384, feed 640, large 3,072 mB/t. Self-test: 122 checks, all pass.
- Designs: scene4.py (large, utility, feed). Large opens with the wrench: three impellers.
## 3. Electric motors (0.8.2) - DONE
- Tested in game: TFMG cable hub drives all three, large motor on large pump at 83% load. Power Grid's device connector stays attached; real wire power through it not tried.
| motor | blocks | SU at 256 (per RPM) |
|---|---|---|
| Small | 1 | 4,096 (16) |
| Medium | 3x1 | 40,960 (160) |
| Large | 3x3x3, shaft at 2nd block | 98,304 (384) |
- Generating kinetic block. Speed in a settings window (click with an empty hand, any part of it), by redstone (0 = set speed, 15 = stop) or DCS. Wrench: other way round. Dyeable. Little LCD with RPM.
- One input, FE, on every block of it. TFMG cable hubs/insulators and Power Grid's Device Connector both feed FE blocks by themselves, so all three systems work with their own connector and we need no code tied to them.
- Uses power by load and speed. 30.72 SU per FE/t (config suPerFe), 10% worse than the motors of Crafts & Additions and New Age (34.13), whose alternator/coils return 45.5 and 34.13, so no gain from a loop with those. TFMG's own generator makes far more FE per SU than any of them; that loop exists in the pack already and we do not touch it.
- Design: scene5.py motor().
## 4. Instruments (0.8.3) - DONE
- Code in package `plant`. Meters clip onto pipes (top or side) instead of sitting in the line. The tank level gauge was there already. Link screen (code + tag) comes with piece 6.
- PipelineData.read(level, pipe) gives fluid, flow, limit, pressure; PipelineTerminalBlock.runs; LampBlock.runs. DCS can use these.
- Flow meter (in line, LCD), pressure gauge (clips on, falls with distance from the last pump), tank level gauge, alarm lamp (green running, red stopped).
- All: comparator or redstone out, display link source, goggles text. Terminals: redstone stops the line.
- Each has a "link" screen: plant code + tag (picture: v8e_link.png).
## 5. Tap (0.8.4) - DONE
- Bolted to the side of a pipe, not in the line. Branch line = another terminal on the tap. A pipeline pipe put against the middle of a line shows a hint to use a tap; it does NOT make a tee by itself (a line in PipelineData has no branches). Owner asked for a tee like Create: tell them.
- plant/ValuePanel + client/ValueScreen: a window with one slider for anything implementing ValuePanel.Dial (reuse for the control valve).
- Sits in a pipeline, takes a set mB/t from what passes, rest goes on. Works while its chunk is loaded. Create pipes connect to it.
## Power sizing (owner, Dec 23: "size everything like that")
- Target: 80% from SU to FE and back. Massive Turbines alternator is the pack's generator: live server config fePerSu 0.026, layerBonus 0 (backup .before-80-percent next to it, set Dec 23, needs a check in game that it was picked up; the owner typed 0.26, 0.026 was meant and said so).
- Our motors stay at 30.72 SU per FE/t (0.026 x 30.72 = 0.80). Nothing we add may return more than it took: battery cabinet gives back at most what went in, breaker panel makes nothing.
- One alternator core at 192 RPM and 1024 resistance = 196,608 SU = about 5,100 FE/t. One maxed boiler on a 1x1 turbine with 9 fans = about 530,000 SU = 13,800 FE/t. 12,000,000 FE in 5 min = 2,000 FE/t = 77,000 SU.
- Size battery cabinets, breaker loads and light posts against those numbers (thousands of FE/t, storage in millions).
## 6. Control system, DCS (0.8.5) - DONE
- Code in package `dcs`: Plant (engine), Script/Expr (language), Kind (devices, add new ones here: read, write, reads, sets), Dcs (saved data, blocks, commands), DcsNet, ScreenBlock/ScreenBlockEntity (walls, desk), ComputerBlock, ControlBoxBlock, Live (client). Client: DcsScreen, Lcd (pages, shared by window and wall), WallRenderer, LinkScreen.
- Linking is sneak + click with empty hands. That replaced sneak + click = keep loaded on terminals; it is a button in the link window now.
- Not done: tablet, joystick-like tag plates, resuming a half-finished rule after a restart (it starts over), valve outlet (comes with the control valve).
- No transmitters. Computer cabinet makes a 4-digit plant code; type it on a gauge, pump, motor, tap, valve, tank, flare or terminal and give it a tag.
- LCD panels join to any wall size like display boards, brass frame. Desk with two monitors and an emergency stop button.
- Pages: Plant (drag devices, draw lines), Trends, Alarms (sound, acknowledge), Rules ("if TK-7 > 95% stop P-201", "if TK-7 > 80% set P-101 to 128 RPM").
- Controls: motor speed and start/stop, pump hold, line start/stop, tap amount, valve outlet, flare setting. Anyone can look, only the owner and added players can change things.
- Data in SavedData, one pass a second, only sent to players with a screen open or a wall in view. Rules run with the control room unloaded.
- Unloaded devices: last value, greyed, with its age. Commands wait until it loads. Pipelines are live and obey at once. A rule on an old value raises NO SIGNAL and changes nothing, unless set to stop.
- NO keep-loaded switch per device (owner's decision).
- Handheld tablet and redstone in/out box if time allows.
- Emergency shutdown (owner said yes): stop pumps, close valves, leftover gas to the flare, siren, in that order.
- IN 0.8 (owner said yes): auto control (hold a level/flow by motor speed), click-to-open device panels, interlocks with the reason shown, alarm priorities + history, operator log.
- OWNER, Dec 23: "add scripts or something to let you or something manage the backend of the dcs and program things, maybe script insert, but I also want block rule editing, go crazy in the dcs". So:
  - Block editor: rules are built by dragging blocks together (WHEN / IF / AND / OR / FOR n SECONDS / SET / RAMP / HOLD / ALARM / WAIT), with tags to pick from a list and live values on the blocks.
  - Script page: the same rules as text. Paste in, copy out, check for errors with the line, dry run, enable. Small own language, no access to anything but tags of this plant; a step limit per second so a bad script cannot lag the server.
  - Blocks and text are two views of one program where possible. Import/export through the clipboard and as files in <world>/tfmgpetro/dcs/, so an admin or Claude can write them from outside; reloaded on command, checked before they run.
  - Commands for ops: /tfmgpetro dcs list, export, import, reload. Everything a script does goes into the operator log.
- Later (0.9): startup/shutdown sequences, refinery page for TFMG machines, tablet alerts.
## 7. Light post (0.8.6, new idea of the owner) - DONE
- Package `power` (Posts = saved data for chunk tickets and monster guard).
- Tall steel lamp post, takes FE. With power: lights the area, stops hostile mobs from spawning there, keeps chunks loaded. No power: all three stop.
- Defaults: 32-block radius, 1 chunk loaded (config up to 3x3), at most 16 loading posts per dimension, about 40 FE/t, 10 s buffer so a flicker does not unload it.
- Out of power in an unloaded chunk means it cannot restart by itself: show that in the tooltip.
- Mob check: natural spawns only (not spawners, not farms with their own post switched off), by a lookup per chunk, so it costs nothing per tick. Fewer mobs should help TPS.
- Light: the lamp itself plus a few hidden light blocks in the air, removed with the post. Can be linked to the DCS: on/off, power, chunk loading.
- Reserve built into BOTH posts: wired post about 5 minutes without power (replaces the 10 s buffer).
- SOLAR post: no wires. Panel on top, reserve lasts a full night plus a rainy day, charges slower in rain, needs open sky. Smaller: 24-block radius, own chunk only. Also takes FE if wired.
- Low reserve: chunk loading is the last thing to go (light first, then mob blocking), so it can recharge by itself.
- Both on the DCS: tag, charge %, power in, on/off, chunk loading on/off, LOW RESERVE alarm.
## 7b. Plant power and safety - DONE in 0.8.6, except the daily report
- Dry-run trip and standby pump are readings (P.dry) plus a rule, not a block.
- ( owner said yes to siren, PA, battery; rest proposed by Claude and not objected to)
- NO own wires or cables. Long distance = Power Grid high voltage, short = any FE cable or TFMG cable.
- Battery cabinet: takes and gives FE, joins side by side, charge on LCD and DCS. Other inputs like the motors (FE, TFMG, Power Grid).
- Breaker panel: FE in, outputs with priority, load per breaker, sheds the least important first, trips and resets from the DCS.
- Siren + PA speakers: linked by plant code. Alarm tones, flashing light, typed announcements shown to and heard by players in range. Volume, range and mute in the config.
- Dry-run trip on pumps, automatic standby pump. Daily report last, if time allows.
## 8. Mixed fluids (0.8.7) - DONE
- SorterBlock at the receiving end makes a line `mixed`; all other lines keep the one-fluid rule, so old lines behave as before. Fluid sensor = flow meter clicked with a bucket.
- Each batch in the line knows its fluid (same once-a-second list). Fluid sensor, four-way valve with one filter per outlet and an overflow outlet.
## 9. Loading arm (0.8.8) - DONE, package `arm`; tried in game on a tank on a bearing (8,000 mB moved), NOT on a real train
- DESIGN (Dec 23), package `pipeline` or new `arm`: one-block pillar foot with a block entity, pillar 3 blocks high (invisible parts like PostBlock), arm drawn by a renderer in jointed pieces (pillar, boom 1, boom 2, drop pipe; shapes in scene3.py VIEW arm, all yellow #fcc93b-like + brass joints; column takes dye).
- Once a second on the server: look for AbstractContraptionEntity in reach (about 5 blocks) that stands still (position unchanged for 1 s; trains: CarriageContraptionEntity.getCarriage().train.speed == 0), take `entity.getContraption().getStorage().getFluids()` (MountedFluidStorageWrapper = IFluidHandler), aim at the nearest block in `contraption.getBlocks()` that has mounted fluid storage (world position by `entity.toGlobalVector`). Connect takes 2 s (arm swings), then move fluid; let go the moment it moves.
- Fill or empty (click with empty hand), redstone pauses, rate 1,000 mB/t in the config, own small tank 16,000 mB; capability at the foot so Create pipes, tanks and pipeline terminals connect. Never lose fluid: simulate first.
- Comparator / DCS kind ARM: flow, connected, on. Test: contraption in the self-test is hard; test the transfer on a MountedFluidStorageWrapper made from a tank and check a real assembled contraption (e.g. gantry or minecart) in the screenshot run.
- Yellow jointed arm, fills or empties tanks on a stopped Create train. Design: scene3.py VIEW arm. Riskiest: moving contraptions.
## 10. Buried pipe and bridges (0.8.9) - DONE: BuriedPipeBlock (own block, 23 looks from vanilla's models), TrestleBlock (tower and bridge)
- DESIGN: buried pipe = a full block that looks like the block it is put into (PipelineBlock keeps its bookkeeping; new state value or own block class that extends PipelineBlock and is drawn as dirt/stone/gravel/sand...), bridge = trestle support model under a pipe that hangs free, chosen by the wrench on the support.
- Buried pipe, bridge/trestle pipe.
## Worth adding on the way
- (Advancements for the new parts and goggles text DONE, all item icons checked in game.) Left: Ponder scenes for pump, motor, DCS and post, recipes without precision mechanisms, advancements, README and recipe chart.
## 11. After all of the above (owner said yes, Dec 23: "do the vat and the stuff after you add the new stuff")
- Vat lag fix: DROPPED. The finding was wrong: onInventoryChanged is called through Create's SmartFluidTankBehaviour, which already limits it to once
  every 8 ticks per tank (3 behaviours, so about once every 3 ticks for a working vat). Measured on a real 3x3x3 vat: 3 to 6 microseconds per tick with
  and without grouping. Tried code is in ~/.cache/tfmgpetro-old/vat-experiment. Not measured: vats with mixers, client side.
- DONE 0.8.10 (package `valve`). Manifold: one block, up to six pipes, a share for each.
- DONE 0.8.10. Control valve: exact mB/t, on the DCS.
## 0.9: see PLAN-0.9.md
## Owner's request, Dec 23 (DONE in 0.8.1, except the tee, which comes with piece 5)
- Pipeline pipe must place like a Create pipe: one pipe where you click, never a ball, straight look from the start. Adding to the end of the line moves to sneak + click.
- One dye colours the whole section between pumps, terminals, valves and tees; sneak + dye one pipe.
- Piece 5 (tap): a pipe placed against the middle of a line should make a tee by itself, like Create.
