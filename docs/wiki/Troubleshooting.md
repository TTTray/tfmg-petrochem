# Troubleshooting

Two things help almost everywhere: **click the block with an empty hand**, and **look at it with Engineer's Goggles**. Most blocks say in words what they are waiting for.

## Refining

| Problem | Check |
|---|---|
| A vat does nothing | Heat first: a burning blaze burner gives 1, a superheated one 2. Heat 3 takes at least two burners. Then the pressure, and whether the catalyst is inside. |
| My cracker makes plastic | Take the industrial mixer off that vat. |
| A tower does nothing | Goggles on its controller. Fluids that are hard to separate need more industrial pipes between outputs. |
| TFMG's naphtha to ethylene recipe is gone | It is off by default, so cracking is worth building. `forceCrackingRoute = false` brings it back. |

## Pipelines

| Problem | Check |
|---|---|
| The line does not start | Click a terminal. It names the reason: no pump, no power, a gap, or no terminal at the other end. |
| Pipes lie side by side but are not joined | Click a terminal once. That joins them. |
| It is slow | The slowest pump sets the flow. Add a pump, or turn it faster. |
| It stopped after a pipe broke | Repair the pipe. The oil is still in the line. |
| A pump far away stands still | Pumps keep the state they were last seen in. Visit it once while it is powered. |

## Machines

| Problem | Check |
|---|---|
| An electric motor runs and pauses | It gets too little power. One TFMG cable hub at 255 V passes about 1,000 FE per tick, so give a large motor several. |
| A pump does not reach | Utility and Boiler Feed Pumps reach as far as a Mechanical Pump. For long pipes use a Between-Bearings Pump. |
| The Loading Arm stays folded | It needs rotation from a cogwheel beside its foot. The train or ship has to stand still, within about five blocks. |
| The Loading Arm ignores my ship | It looks for a port on the hull that touches a tank or has pipes to one. |
| The flare is not lit | Click it. No fuel, a fluid that does not burn, or a redstone signal of 15 at the base. |

## Big units and selling

| Problem | Check |
|---|---|
| A unit stands still | Click it with an empty hand. It says what is missing. |
| It says TRIPPED | It ran out of cooling water. Bring the water back, then click it with an empty hand. Only with `trips` switched on. |
| It is slow | Goggles show whether it is turned down, still starting up, or without cooling. |
| A Metering Valve does not open | It needs a new pulse: switch the signal off and on again. It may be closed in its window, or a Create pipe behind it has no pump. While it sells, a redstone signal keeps it shut and somebody else's purchase may still be running. |
| An Export Dock takes nothing | It takes only what is ordered. Click it for the list. |

## Control system

| Problem | Check |
|---|---|
| Motors run slower than they are set | Look at the POWER page. Power is short, and it slows them down until there is enough. |
| A route does not send | The FARM page says why under the route. Most often the valve is on MANUAL or an end is not loaded. |
| Nothing comes out of a power line | Click the last pylon with an empty hand, so it gives power out. The end where power goes in has to be loaded. |
| A device is grey | Its chunk is not loaded. You see the last value, and orders wait for it. A [Light Post](Power.md) can keep it loaded. |
| My program ignores a device | You set it by hand, so it is on MANUAL. Press AUTO. |
| Everything stopped | Somebody pressed the emergency stop. Press *Reset stop*. |
