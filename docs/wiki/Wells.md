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

**Fracking.** A well in shale gives nothing until the rock is cracked:
- A **Frac Blender** mixes water, a block of sand and 5 mB of ethylene glycol a bucket into frac fluid.
- **Frac Pumps** put it under pressure, 50 mB per tick each for 24,576 SU at 256 RPM. The rock cracks from 150 mB per tick on, so it takes three or more side by side. With less most of it leaks away.
- Pipe it into the **right side** of the wellhead, seen from its front. A frack takes 400 buckets, a little over two minutes with three pumps.
- Then the gas flows. It weakens like any other well, and another frack brings it back to full.
- Two fifths of the water come back as **Produced Water** on the left side. A **Water Treatment Skid** cleans it for the next frack.

Nothing leaks, explodes or shakes. Everything is in the config under `[wells]`: speeds, flows, how fast wells weaken (0 = never), and the size of the fields.

## Pictures

![The map of the Seismic Scanner: orange is oil, blue is gas, striped is shale](img/well_scan.webp)

![Blender and frac pumps, from the Ponder scene](img/well_frac.webp)
