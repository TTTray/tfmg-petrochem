# Valves and instruments

## Control valve and manifold

![A manifold sharing out one fluid](img/valves.webp)

- **Control Valve**: lets exactly the set amount through, from back to front, up to 3,072 mB per tick (click to set). Works with Create pipes, tanks and
  machines. Redstone turns it down, 15 shuts it, a comparator reads the flow, and it can be linked to a control system.
- **Manifold**: one block for up to six pipes. The wrench makes a side an inlet (green collar) or an outlet, a click on an outlet sets its share. What a
  full outlet cannot take goes to the others. A control system can set the shares too.

## Instruments

![Flow meter, pressure gauge and alarm lamp](img/instruments.webp)

![Pipe labels on a pipeline and a Create pipe](img/labels.webp)

- **Flow Meter** and **Pressure Gauge** go on top or at the side of a pipeline or any Create pipe. Pressure is highest behind a pump and
  falls towards the next one, so you can see where a line is weak. Both work with goggles, comparators and display links.
- **Pipe Label**: says what is in the pipe and which way it flows. Yellow is explosive, brown burns, green is water, blue is any other gas, grey the rest. It keeps
  the last name when the pipe runs empty.
- **Alarm Lamp**: on a motor, pump or pipeline terminal it is green while that runs and red when it stands still. Anywhere else a redstone
  signal makes it green.
- A redstone signal at either **terminal** stops the pipeline.
