# Loading arm

![The arm connected to a ship](img/arm.webp)

It stands on the foot of Create's Mechanical Arm and needs **rotation**: put a cogwheel beside it. It takes 8 SU per RPM, moves fluid at full rate from 64 RPM on
(slower below that) and swings faster the faster it turns. Config: `[loadingArm] stress`.

Put it next to a track. When a train (or any other contraption) with a fluid tank stands still within about five blocks, the arm swings over and fills
the tank, or empties it (click to change). It lets go the moment the tank moves. Pipes, tanks and a Pipeline Terminal connect to its foot, redstone
pauses it, and it can be linked to a control system. Config: `[loadingArm] rate`, 1,000 mB per tick.

**Ships (Sable / Create Aeronautics):** the arm connects to a port on the hull: a Docking Connector, a Portable Fluid Interface (Create, Create Encased),
a Portable Fuel Interface (Steam 'n' Rails) or a Nozzle Socket (Loconautics); other blocks can be added to the block tag `tfmgpetro:loading_ports`. It fills or
empties the tanks that touch the port or hang on pipes from it, no pump needed. It follows a ship that drifts slowly and lets go when it leaves.
