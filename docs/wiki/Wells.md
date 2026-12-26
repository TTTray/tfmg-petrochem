# Oil and gas wells

![A rig on a ship drills through the bedrock from above](img/well_rig.webp)

What is in the ground is worked out from the seed of the world. **Nothing is generated**, so land that has long been explored has it too. TFMG's own deposits and pumpjacks stay as they are.

1. **Look.** A **Seismic Scanner** shows a map of 512 by 512 blocks round you: orange is oil, blue is gas, the brighter the richer. Striped is **shale**: wide, mostly gas, but it has to be fracked. Dark is nothing.
2. **Drill.** A **Drilling Rig** drills straight down from where it stands, one block wide. Build a derrick round it, or put it on a **Sable ship** and hover up to 48 blocks over the spot, over land or sea. Drift a block and a half and it stops.
   It needs rotation from the side (12,288 SU at 256 RPM), a **Drill Bit**, one **Drill Pipe** for every 8 blocks and one **Well Casing** for every block, by hand or hopper. Pipe in **Drilling Mud** (water and clay in a mixer), or it is four times slower.
   A hole of 130 blocks takes about two minutes. The pipes come back up, a bit lasts about two wells.
3. **Through the bedrock.** At the bottom it opens one block of the bedrock and taps what is there. There is no hole into the void. It leaves a **Wellhead** on top, and the rig can go on to the next spot.
   It stops at anything that somebody has built, and says what and where. If it runs out of something, it goes on later; another rig can go on with the same hole.
4. **Flow.** Raw gas leaves the wellhead at the front, crude oil at the back. A new well flows by itself, up to 160 mB of gas and 60 mB of oil per tick. In a few hours of flowing it weakens to a third and **stays there, it never runs dry**. A shaft from above pumps it and brings about half of its full flow more.
   You can also take the wellhead off and set a **pumpjack of TFMG** on the casing: it finds the oil at the bottom like in one of TFMG's own deposits. Redstone shuts a well. Wells closer than 24 blocks share what is there.

**Fracking.** A well in shale gives nothing until the rock is cracked. For that you **build a skid** and haul it from well to well, on a Sable ship or truck, or just on the ground. Three blocks do the work, everything round them is up to you:
- **Frac Pump Heads:** line them up on one shaft. Each moves 50 mB per tick at 256 RPM for 8,192 SU. The rock cracks from 150 mB per tick on, so it takes three or more; with less most of it leaks away.
- **Frac Mixer:** put it in the same row. It takes water and ethylene glycol from tanks, and sand from vaults and barrels that touch it: a block of sand and 5 mB of glycol a bucket. One mixer feeds four pump heads.
  You can also mix Frac Fluid at home and put a tank of it against a pump head.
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

![Five pump heads and a mixer in a row. Everything else is ordinary Create](img/well_frac_near.webp)
