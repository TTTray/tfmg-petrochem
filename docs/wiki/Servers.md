# Servers and config

The settings are in `config/tfmgpetro-common.toml`. What only you see, such as simpler flames for a weak PC, is in `config/tfmgpetro-client.toml` and in the
game under Mods > TFMG: Petrochemical Works > Config.

**Server and players need the same version of the mod.**

## What it costs

- A large tank is one block with data, however big it is. The rest are plain blocks.
- A pipeline is a few numbers saved with the world. A 3,000 block line takes about 4 microseconds per second.
- A whole refinery (4 pipelines, 12 tanks, 12 motors, 20 meters, lights and a big flare) adds about 0.2 to 0.35 ms to a server tick of 50 ms, and about
  0.13 ms to a frame on a fast graphics card.
- With a shader pack, or with Flywheel switched off, glass pumps cost more, because the processor draws them.
- Flares are drawn by the players' own computers. The server only counts the fuel.
- Chunk loading is limited: 8 pipelines and 16 light posts per dimension by default. Both can be switched off.

## Commands

For operators, about the [control system](Control-system.md):

| Command | Does |
|---|---|
| `/tfmgpetro dcs list` | Lists every plant and its code |
| `/tfmgpetro dcs export <code>` | Writes its program to `<world>/tfmgpetro/dcs/<code>.txt` |
| `/tfmgpetro dcs import <code>` | Reads it back in. A file with a mistake changes nothing. |
| `/tfmgpetro dcs reload` | Reads all of them |

## Every setting

The spacing of each tall tower is under `[towers.pipesBetweenOutputs]`, one line per fluid.

### General

| Setting | Default | |
|---|---|---|
| `forceCrackingRoute` | true | Removes TFMG's shortcut recipe that turns naphtha straight into ethylene + propylene in a heated vat. With this on, ethylene and propylene only come from cracking feeds into charge gas and fractionating it in a distillation tower. Takes effect on /reload or world load. |
| `fasterSteelTanks` | true | Lets TFMG's own steel tanks do the same with much less work: fluid going in or out no longer visits every block of the tank, and blocks that only stand there are not asked to draw. Turn it off if another mod changes those tanks too. |
| `maxLargeTankWidth` | 48 | Longest side of a large steel tank's footprint, in blocks. Size does not affect pumping lag. Must be the same on server and clients. |
| `maxLargeTankHeight` | 48 | Tallest large steel tank, in blocks. |
| `flareOverflowPercent` | 95 | A TFMG flarestack standing on a large steel tank burns off what goes over this fill percentage. 0 turns that off. |
| `displayBoardTankRange` | 96 | How far (in blocks) a display link on a large tank looks for other large tanks to list. |

### [tankFires]

| Setting | Default | |
|---|---|---|
| `mode` | OFF | OFF = nothing ever burns. SAFE = fire and bangs, hurts whoever stands close, never breaks or ignites blocks. LEAKS = also: player arrows and bullets punch holes, fuel runs out and burns on the ground. Still no block is ever broken. FULL = all of that, and explosions break blocks and fire spreads. A tank of gasoline that goes off is gone. |
| `explosions` | true | Let gases and light fuels explode. If false they only burn, like oil. |
| `explosionsIgniteTanks` | true | Explosions (TNT, shells) that hit a tank set it on fire. Those of creepers and other mobs never do. |
| `burnSeconds` | 120 | How long something burns before the fire dies by itself. A water bucket puts it out at once. |
| `fuseSeconds` | 5 | Seconds until gases and light fuels go off. Water or foam that comes down on them holds that up. |
| `lightningIgnites` | true | Lightning lights what it hits. A lightning rod close by draws it away. |
| `spreadToNeighbours` | true | A fire that nobody fights goes over to tanks and units within 4 blocks after ten seconds. |
| `bigUnitsBurn` | true | Columns, furnaces, quench towers and exchangers can burn too. They stand still while they do and are never damaged by it. |
| `monitorRate` | 200 | mB of water or foam a fire monitor uses per tick while it sprays. |
| `monitorRange` | 48 | How far away a fire monitor sees a fire, in blocks. |
| `burnPercentPerSecond` | 0.25 | Percent of the tank's capacity a fire uses up per second. |
| `maxExplosionPower` | 8.0 | Strongest explosion a full tank can make. TNT is 4, a charged creeper 6. |
| `maxTankBlast` | 14.0 | Strongest explosion when a tank bursts in FULL. It grows with what is in it: a full 5 x 5 x 9 tank makes 10. |
| `gunsAndCannons` | true | Player bullets and cannon shots punch holes in LEAKS and FULL. For NTGL, Create Gunsmithing and Create Big Cannons. |
| `burningProjectileIgnitionChance` | 1.0 | Chance a burning arrow or incendiary shot ignites fuel when it makes a new tank hole. 0 never, 1 always. |
| `bulletIgnitionChance` | 0.15 | Chance an ordinary bullet or cannon shot ignites fuel when it makes a new tank hole. 0 never, 1 always. |
| `maxPuncturesPerMachine` | holesByDefault(fileAsItWas( | At this limit the oldest holes merge to make room for the next shot. Set to 0 to disable holes. |
| `holeRate` | 250 | mB per second out of a hole with one block of fluid above it. Four blocks make it twice that. |
| `largestPuddle` | 300 | Most blocks of ground one puddle covers. |
| `explosionFluidLossPercent` | 20 | Percent of its contents a tank loses when it explodes. |

### [towers]

| Setting | Default | |
|---|---|---|
| `tallTowers` | true | Fluids that are hard to separate need more industrial pipes between the outputs, so a taller tower. Off = every tower works with one pipe between outputs, like stock TFMG. |
| `requireSplitters` | true | Charge gas gives ethylene-ethane and propylene-propane mixes that need their own splitter towers. Off = the charge gas tower gives pure ethylene and propylene. Takes effect on /reload or world load. |

### [power]

| Setting | Default | |
|---|---|---|
| `lightPostUse` | 40 | FE per tick of the wired light post with everything on. |
| `solarPostUse` | 20 | The same for the solar one. Its panel gives up to five times this at noon. |
| `lightPostRadius` | 32 | Blocks around the wired post that are lit and free of new monsters. |
| `solarPostRadius` | 24 | The same for the solar one. |
| `lightPostChunks` | 0 | Chunks a wired post keeps loaded: 0 its own, 1 three by three, -1 none, for solar ones neither. |
| `lightPostsLoading` | 16 | Posts that may keep chunks loaded, in each dimension. |
| `batteryCapacity` | 4000000 | FE one battery cabinet holds. |
| `batteryRate` | 4000 | FE per tick each cabinet takes and gives. |
| `breakerRate` | 16000 | FE per tick a breaker panel can hand on. |
| `pylonSpan` | 128 | Blocks a wire between two pylons may be long. |
| `powerLineRate` | 32000 | FE per tick a power line carries, all of its pylons together. |
| `powerLineLoss` | 2 | Percent lost on every 1,000 blocks of wire. |
| `pylonsLoading` | 8 | Pylons that may keep 3 x 3 chunks loaded, in each dimension. A wrench switches that for one pylon. |
| `sirenRange` | 64 | How far sirens and announcements reach, in blocks. 0 for silence. |

### [units]

| Setting | Default | |
|---|---|---|
| `columnTallness` | 1.0 | Height of columns: 1 makes the ethylene splitter 60 and the propylene splitter 72 blocks, 0.5 half of that. |
| `columnRate` | 40 | mB of feed a cooled column splits per tick. Without cooling two fifths of it. |
| `furnaceRate` | 10 | mB of feed one furnace section cracks per tick. |
| `furnaceFuel` | 5 | mB of fuel one furnace section burns per tick. |
| `quenchRate` | 120 | mB of hot gas a quench tower cools per tick. |
| `coolingRate` | 100 | mB of warm water one cooling cell cools per tick at 256 RPM. |
| `chillerRate` | 40 | mB of cooling fluid a chiller chills per tick at 256 RPM. |
| `trainRate` | 100 | The same for each section of a chiller train. |
| `bigPipeRate` | 16000 | mB per tick a line of big pipes passes at most. |
| `shipReach` | 4 | How far a unit on a ship may be off its foundation, in blocks, to be lowered onto it. |
| `chillerLoad` | 384.0 | Stress a chiller skid needs, in SU per RPM. |
| `trainLoad` | 768.0 | Stress each section of a chiller train needs, in SU per RPM. These are the big compressors of a plant. |
| `coolingLoad` | 128.0 | Stress the fan of each cooling tower cell needs, in SU per RPM. |
| `furnaceLoad` | 256.0 | Stress the fans of each furnace section need, in SU per RPM. A section of the big one is worth three. |
| `towerLoad` | 48.0 | Stress the pumps of a tower need, in SU per RPM, before the trays. |
| `trayLoad` | 24.0 | And for each layer inside. A tower 3 wide with 14 trays is the work of one large motor; 4 wide half more, 5 wide twice as much. |
| `load` | 1.0 | All of these together, and the cold box: 2 = a plant needs twice the power, 0.5 = half. |
| `withoutRotation` | 0.25 | What part of its full rate a tower or furnace does without any rotation. |
| `machinesPumpThemselves` | false | Machines and towers push their products into big pipes by themselves while they turn. Off: every outlet needs a pump. |
| `crownsHotWater` | false | Let cooling towers take the hot water of the mod CROWNS. Its blocks are never touched, only the water. |
| `exchangerRate` | 120 | mB of hot gas a heat exchanger takes per tick. |
| `startupSeconds` | 0 | Seconds a column, quench tower, exchanger or chiller needs from standing still to its full rate. It does that by itself. 0 = always at once. |
| `trips` | false | A unit that loses its cooling water while it works shuts itself down and sends its gas to a flare close by. A click or the control room starts it again. Off = it only waits for water. |
| `tripSeconds` | 10 | Seconds without cooling before that happens. |
| `tripFlareReach` | 96 | How far away that flare may be, in blocks. |

### [gas]

| Setting | Default | |
|---|---|---|
| `gasRate` | 120 | mB of gas an amine tower, a glycol tower or a turboexpander takes per tick. A separator takes twice as much. |
| `lngRate` | 100 | mB of methane a cold box turns into a tenth as much liquid per tick at 256 RPM. |
| `coldBoxLoad` | 1152.0 | Stress a cold box needs, in SU per RPM. |
| `expanderSu` | 8192.0 | SU a turboexpander gives while it works. |

### [wells]

| Setting | Default | |
|---|---|---|
| `drillSpeed` | 2.0 | Blocks a drill string cuts per second through stone at 256 RPM with mud. Without mud half. |
| `drillSuPerRpm` | 48.0 | Stress a drilling rig needs, in SU per RPM. |
| `declineHours` | 3.0 | Hours of flowing in which a well loses most of its first pressure. It then goes on with what is left for good. 0 = wells never weaken. |
| `declineTo` | 0.3 | What part of its first flow is left then. |
| `fracPumpSuPerRpm` | 32.0 | Stress a pump head needs, in SU per RPM. |
| `oilRate` | 60 | mB of crude per tick from the richest oil. |
| `gasRate` | 160 | mB of raw gas per tick from the richest gas. |
| `spacing` | 24 | Wells closer than this to each other share what is there. |
| `fracBuckets` | 400 | Buckets of pressurized fluid one frack takes. |
| `fracRate` | 150 | mB per tick it takes to crack the rock. With less most of it only leaks away. |
| `fracPumpRate` | 50 | mB a pump head moves per tick at 256 RPM. |
| `fracMixerRate` | 200 | mB a frac mixer mixes per tick at 256 RPM. |
| `interfaceReach` | 8 | How far a frac interface reaches out to a wellhead, in blocks. |
| `fieldSize` | 220 | Size of oil and gas fields, in blocks. Changing it moves all of them. |
| `mudPerBlock` | 50 | mB of drilling mud for every block. |

### [trade]

| Setting | Default | |
|---|---|---|
| `meterRate` | 500 | mB per tick a metering valve lets through. |

### [loadingArm]

| Setting | Default | |
|---|---|---|
| `rate` | 1000 | mB per tick it moves at 64 RPM and more. |
| `stress` | 8.0 | Stress it needs, in SU per RPM. It works at full rate from 64 RPM on, slower below that, and swings faster the faster it turns. |

### [control]

| Setting | Default | |
|---|---|---|
| `devices` | 200 | Devices one control system can have. |
| `tabletRange` | 0 | How far from its computer a tablet works, in blocks. 0 = everywhere, in every dimension. |

### [bigPump]

| Setting | Default | |
|---|---|---|
| `flow` | 8 | How many times the flow of a mechanical pump at the same speed. A mechanical pump moves half its RPM in mB per tick. |
| `suPerRpm` | 128.0 | Stress impact in SU per RPM. A mechanical pump is 4. |
| `range` | 128 | How many pipes it reaches on either side. A mechanical pump reaches 16. |

### [largePump]

| Setting | Default | |
|---|---|---|
| `flow` | 24 | Times the flow of a mechanical pump. |
| `suPerRpm` | 320.0 | Stress impact in SU per RPM. |
| `pipelineBlocks` | 1500 | Blocks of pipeline one of these can push through. |

### [feedPump]

| Setting | Default | |
|---|---|---|
| `flow` | 5 | Times the flow of a mechanical pump. |
| `suPerRpm` | 12.0 | Stress impact in SU per RPM. |

### [utilityPump]

| Setting | Default | |
|---|---|---|
| `flow` | 3 | Times the flow of a mechanical pump. |
| `suPerRpm` | 8.0 | Stress impact in SU per RPM. |

### [motors]

| Setting | Default | |
|---|---|---|
| `smallSuPerRpm` | 16 | Stress capacity in SU per RPM. |
| `mediumSuPerRpm` | 160 | Stress capacity in SU per RPM. |
| `largeSuPerRpm` | 384 | Stress capacity in SU per RPM. |
| `idleOnFe` | 5.0 | The same for motors that get only FE, from cables or trays. |
| `suPerFe` | 30.72 | SU one FE per tick is good for. The motors of Crafts & Additions and New Age give 34.1, their generators turn 34.1 to 45.5 SU back into one. |

### [powerGrid]

| Setting | Default | |
|---|---|---|
| `leastVolts` | 120 | Volts from which our machines run at full power. Below they get less, above they need fewer amps. |
| `volts` | 240 | Volts a new battery cabinet or pylon gives. Each can be set at its front. |
| `motorEfficiency` | 0.9 | How much rotation our motors make of what they take from wires, compared to Power Grid's own motors. |

### [plantPower]

| Setting | Default | |
|---|---|---|
| `fePerSu` | 0.026 | FE a generator makes of one SU for one tick. With 30.72 SU for one FE in our motors, 0.026 gives back 80%. Never makes more than the motors take. |
| `transformerLoss` | 1.0 | Percent a transformer loses. |
| `generatorStress` | 34560 | SU per RPM a generator takes at full load: 34560 is all a 5 x 5 turbine of Massive Turbines gives. |
| `smallGeneratorStress` | 13686 | The same for the small one: a 3 x 3 turbine. |
| `ductRate` | 200000 | FE per tick a power duct carries, all of it together. |
| `trayRate` | 25000 | FE per tick a cable tray carries. |
| `transformerRate` | 5000 | FE per tick a unit transformer passes on. |
| `bigTransformerRate` | 25000 | FE per tick a big transformer passes on. |
| `highLineRate` | 200000 | FE per tick a line of power pylons carries with a Line Transformer at both ends, 69,000 volts. |
| `highVolts` | 13800 | Volts between a power duct and the wires of Power Grid. |
| `lowVolts` | 480 | Volts between a cable tray and the wires of Power Grid. |

### [electrolyzer]

| Setting | Default | |
|---|---|---|
| `water` | 10 | mB of water per tick. |
| `power` | 400 | FE per tick at that rate. |

### [pipeline]

| Setting | Default | |
|---|---|---|
| `pipesPerClick` | 3 | How many pipes one click adds to the end of a line. Hold the button to keep going, sneak to place one. |
| `blocksPerPump` | 500 | Blocks of pipeline one Between-Bearings Pump is good for. Longer lines need more pumps along the way. |
| `flowFallsWithLength` | lossesByDefault(fileAsItWas( | true = the longer a pipeline is for its pumps, the less it moves: all of it up to a tenth of what the pumps are good for, half at two fifths, a third at the very end, and beyond that ever less. More pumps share the length, so each one helps. false = the full flow up to blocksPerPump for every pump, and nothing at all beyond. A new config file starts with true. A file from before this setting existed gets false, so that pipelines which are there already run on as they did; set it to true to switch it on. |
| `inputRange` | 16 | How many blocks of ordinary pipe a sending Pipeline Terminal reaches to a tank, which it then draws from without a pump. |
| `inputRate` | 1024 | mB per tick a terminal draws by itself. A faster pump pushing into it, or pumps on the line, move more. |
| `blocksPerSecond` | 40 | How fast the oil travels, in blocks per second. |
| `keepLoaded` | true | Let pipelines keep the chunks at their start loaded. Off = no pipeline ever does; the oil field then only works while someone is near. A single line can be switched in game: sneak and click its terminal with empty hands. |
| `keepLoadedRadius` | 1 | The sending terminal keeps its surroundings loaded so the pumpjack there keeps working: 0 = its own chunk, 1 = 3 x 3 chunks, 2 = 5 x 5. This is the only part of a pipeline that costs anything. -1 = never. |
| `keepLoadedLimit` | 8 | At most this many pipelines per dimension keep their start loaded. The rest only work with what is in their tank. |

### [flare]

| Setting | Default | |
|---|---|---|
| `maxPerTick` | 4000 | Most mB per tick a wide flare cap (on a Flare Stack Hull) burns, all fluids together. A TFMG flarestack burns 100. |
| `smallMaxPerTick` | 500 | The same for a small flare cap: on a slim Flare Stack, a pipe or straight on a tank. |
| `smallOverflowPercent` | 80 | How full (in percent) a large tank has to be before a small flare on it lights. A wide one uses flareOverflowPercent. Every flare can be set by itself: click it with an empty hand. |
| `flameHeight` | 20.0 | Flame height in blocks of a wide flare at full burn. |
| `smallFlameHeight` | 4.0 | Flame height in blocks of a small flare at full burn. |
| `visibleDistance` | 8000 | From how many blocks away a burning flare can be seen, even past the render distance. |
| `flameSize` | 1.0 | Flame and glow size of all flares together, on top of the heights above. |
| `flameHurts` | true | Standing in the flame sets you on fire. |
| `glowStrength` | 1.0 | How strong the glow around the flame is. 0 = flame only. |
| `sound` | true | Roar while burning and whoomp when lighting up. |
| `roarVolume` | 0.8 | Loudness of the roar at full burn. It gets quieter and higher with a smaller flame. |
| `igniteVolume` | 1.0 | Loudness of the ignition whoomp. |
| `soundDistance` | 200 | From how many blocks away a flare at full burn can be heard. Smaller flames carry less far. |
