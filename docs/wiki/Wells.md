# Oil and gas wells

![A rig on a ship drills through the bedrock from above](img/well_rig.webp)

What is in the ground is worked out from the seed of the world. **Nothing is generated**, so land that has long been explored has it too. TFMG's own deposits and pumpjacks stay as they are.

1. **Look.** A **Seismic Scanner** shows a map of 512 by 512 blocks round you: orange is oil, blue is gas, the brighter the richer. Striped is **shale**: wide, mostly gas, but it has to be fracked. Dark is nothing.
2. **Drill.** Put a **Drill Head** over the spot and stack **Drill Stems** on it. They hang together as one string. Something has to push the string down: a **Mechanical Piston** with extension poles, a rope pulley, a gantry, whatever moves blocks in Create. At the end of a stroke pull the piston back, put more stems on, push again. Set the piston one whole stroke and two blocks above the table: ten extension poles, piston twelve blocks above the head. Then there is room for ten new stems above the ground each time. Click the string with a stack of stems, each goes on top.
   A **Rotary Table** beside the string turns it, with a shaft from behind (12,288 SU at 256 RPM). A string that does not turn does not cut. Pipe **Drilling Mud** (water and clay in a mixer) into the table and it goes twice as fast. What is cut goes into a chest, vault or hopper that touches the table, or drops on top of it. A comparator on it gives a full signal when the well is through.
   Nothing wears out, but head and stems stay in the ground: a well takes a stem for every block. TFMG's **industrial pipe** can be used in the string as well.
3. **Through the bedrock.** The string cuts the bedrock too, except for the last layer. That one it opens and taps what is there, so there is no hole into the void. It stops at anything that somebody has built, and the table says what and where.
   **On a Sable ship** the table holds the ship still and level over the hole as long as the string is in the ground, and leaves the string there when the well is through. Set the piston one stroke above the table: while it goes back, the string has to touch the table or the hull, or it falls off the ship.
4. **Flow.** Put a **Wellhead** on top of the string and take the liquids away with pumps. Raw gas leaves it at the front, crude oil at the back. A new well flows by itself, up to 160 mB of gas and 60 mB of oil per tick. In a few hours of flowing it weakens to a third and **stays there, it never runs dry**. A shaft from above pumps it and brings about half of its full flow more.
   You can also set a **pumpjack of TFMG** on the string instead: it finds the oil at the bottom like in one of TFMG's own deposits. Redstone shuts a well. Wells closer than 24 blocks share what is there.

Drilling Rigs from before 0.8.45 still work with the pipes and casing they have, but neither can be crafted any more.

**Fracking.** A well in shale gives nothing until the rock is cracked. For that you **build a skid** and haul it from well to well, on a Sable ship or truck, or just on the ground. Three blocks do the work, everything round them is up to you:
- **Frac Pump Heads:** line them up on one shaft. Each moves 50 mB per tick at 256 RPM for 8,192 SU. The rock cracks from 150 mB per tick on, so it takes three or more; with less most of it leaks away.
- **Frac Fluid:** a Create **Mechanical Mixer** over a **Basin** makes it from 1000 mB water, one sand and 5 mB ethylene glycol. The pump heads take it from a tank or Basin that touches one of them, or from a pipe into one. A skid drinks faster than one mixer makes it, so pump it into a big tank first and put that against a head.
  Worlds that have the old Frac Mixer block keep it working, it is only no longer made.
- **Frac Interface:** works like Create's Portable Fluid Interface, only for a wellhead. Put it against the row so that it looks at the well, for example out of the bottom of a ship. Hold still with a wellhead within 8 blocks in front of it, and a copper arm comes out,
  leans over if it has to and locks on; the job starts by itself. Move off and it lets go. Click it to stop, redstone stops it too. An **empty tank against it** takes the dirty water back.

A frack takes 400 buckets, a little over two minutes with three pump heads. The **well remembers how far it is**, so a small skid can go home and come again. Two fifths of the water come back as **Produced Water**; without a tank on the skid it waits in the
wellhead and comes out at its sides. A **Water Treatment Skid** cleans it for the next frack. The gas weakens like in any other well, and another frack brings it back to full. The rig and the pumps can be on the same ship.
Create's own trains and contraptions stop the machines on them, so it has to be a Sable vehicle or stand on the ground.

Nothing leaks, explodes or shakes. Everything is in the config under `[wells]`: speeds, flows, how fast wells weaken (0 = never), and the size of the fields.

## Pictures

![The map of the Seismic Scanner: orange is oil, blue is gas, striped is shale](img/well_scan.webp)

![The rig itself, with a shaft from the motor and mud from the tank](img/well_rig_near.webp)

![A frac skid on a ship, locked on to a well](img/well_frac.webp)

![Pump heads in a row. The Frac Fluid comes from a Basin under a Mechanical Mixer, everything else is ordinary Create](img/well_frac_near.webp)
