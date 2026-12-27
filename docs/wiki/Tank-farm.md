# Tank farm and low power

## Tank farm and pipelines

![Two products on one line. Each far tank is filled in turn](img/dcs_farm.webp)

![How it is built, from the Ponder scene of the Sorting Valve](img/ponder_tank_farm.webp)

The **FARM** page of the control system sends several products down one line, one after the other. It shows every linked tank with what is in it, and every line with what is on its way.

1. Build it once: every tank at the sending end gets a pump and a Control Valve (or Metering Valve or tap) that leads to the same Pipeline Terminal. At the far end a **Sorting Valve** shares the products out to their tanks. It has room for three products, and a fourth outlet for the rest.
2. Link the tanks, the valves and one terminal of the line.
3. On the FARM page choose *From*, *Through*, *Pipeline* and *To* and press *Add route*, one for each product. Click a route to change it.

- **AUTO**: whenever the line is free, the far tank that is lowest gets the next lot (200 buckets unless you change it). It stops at 95 % and counts what is still in the pipe, so nothing runs over. The near tank keeps 5 %.
- **Send**: type how many buckets and it sends that much once, before anything on AUTO. With a Metering Valve that is exact to the bucket, with others it can be off by a second's flow.
- It never sends into a tank with another product in it. When nothing flows for a minute it raises an alarm, tries the next route and comes back after two minutes.
- Both ends have to be loaded while it works, the line between them does not. A Light Post keeps an end loaded.
- Working a valve by hand puts it on MANUAL, and the farm leaves it alone until you press AUTO there.

## When power is short

![The supply is gone, the motor is being slowed down](img/dcs_power.webp)

The **POWER** page shows what the motors use, how full batteries and power lines are, and slows motors down by itself while there is too little.

- **Power is short** when a linked battery is below 20 % and falling, when a linked power line cannot give what is wanted, or when a linked motor does not get enough.
- It then goes down in ten steps, three seconds each, until it is enough. Click a motor on the page to choose whether it is slowed **first**, in the **middle**, **last** or **never**. No motor goes below a quarter of the speed it is set to, and that setting is kept.
- When there is enough again and batteries are back at 35 %, it goes up again step by step. If that was too early it waits longer the next time.
- An alarm tells about it. Programs can read `$saving`, 0 to 10, to stop other things as well. The button on the page switches all of it off.
- Only what turns is slowed. Lights and other mods' machines are left to the Breaker Panel.
