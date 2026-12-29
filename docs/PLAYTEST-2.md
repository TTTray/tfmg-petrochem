# Fix list, playtest 2 (0.8.57, Dec 29 2026)

Fixed in 0.8.58 on the night of Dec 29. A tick means done; a few say what is different or left.
Screenshots: `~/Games/petro-test/game/screenshots/2026-12-29_*.png`

## Broken
- [x] **1. Tank on an open pipe end never connects** (kerosene, 00.40.38). If the Big Steel Pipe is there first and the tank comes second, the pipe looks joined but keeps an old note that nothing is there. Kerosene fills up (15,999 mB) and stops the tower. `BigPipeBlock.updateShape`: the state does not change, so `BigPipes.touch` is never called.
- [x] **2. Big pipe T has a hole in its side** (00.36.05, 00.36.16). The middle piece for three-way joints is missing (Create draws a casing there).
- [x] **3. Big pipe grabs a tank it only passes, and a wrench can't undo it** (00.36.34). The wrench only works between two big pipes. It should cut any side, also to a tank or machine, and the cut should stay. The pipe should not pop back.
- [x] **4. No glass version of the big pipe.** A wrench turns normal pipes into glass, so people expect it here.
- [x] **5. Two flanges on the end piece** (00.37.36). An end should have one, on the open side.
- [x] **6. Tower door, new half stays shut** (00.29.57). A second hatch put on an open door starts out shut. It should copy the door it joins.
- [x] **7. Door looks odd when it opens.** It jumps open with no movement. Make it swing, and check how the open door looks. Tower doors swing. Doors on furnaces and cold boxes still jump.
- [x] **8. Pipeline laid right up to a tank leaves no room for the last terminal.** (Found by Claude.) The terminal should replace the last pipe.

## Confusing
- [x] **9. Tower outlets.** Nobody can tell which flange gives what. "Product 1, 2, 3" should be real names from the start, readable from the ground, with the full order in the goggles.
- [x] **10. Warm water.** Nothing shows where it comes out. Give it its own marked flange.
- [x] **11. Tower goggles.** Say which product is blocking, and where its flange is.
- [x] **12. Petrol should be Gasoline.** TFMG says Petrol in English (UK), and the test game is set to UK. Set the test game to US and make it say Gasoline in both.

## Looks
- [x] **13. Tower Shell item** is a plain steel box in the inventory. Make it a curved piece of wall or a ring.

## New things
- [x] **14. Creative pump** for testing: pumps with no rotation, works in every direction.
- [x] **15. Heat the crude before the tower.** A simple, cheap crude heater, not the cabin furnace.

## Decided
- [x] **16. Should the tower pump its own products?** Now its motor pushes them out into big pipes. Normal pipes need a pump. Suggestion: take it out, so every outlet needs its own pump like the rest of Create. Done as you said: every outlet needs its own pump. A server setting brings the old way back.
- [x] **17. Do we need the big pipes?** A 4x4 tower makes 32 mB per tick, normal pipes are enough for that. Suggestion: fix them, keep them for main lines, use normal pipes at towers. Fixed and kept. Normal pipes work at towers too.
- [x] **18. Towers bigger than 5x5?** 5x5 is the biggest now and makes twice as much as a 4x4. Kept at 5x5.

## Test world
- [x] **19. Station 3:** the crude pipe runs right under the water tank, so it joined it. That creative tank swallows anything, so it ate the crude, on the ready-made tower too. Move the tank.
- [x] **20. Station 3:** product tanks are too small, heavy oil (64,000) and diesel (32,000) are full already. Use large ones.
- [x] **21. Station 3:** the coloured lines don't say what is in them. Put "Heavy oil", "Diesel" and "Kerosene" on them.
- [x] **22. Station 2:** petrol had no way out, so the tower stood still. Add its pump and tank.
- [x] **23. Use the creative pump** (14) everywhere pumping isn't what is being tested.

## Works
- Building a tower by hand, trays, head, bolting, 5x5 towers.
- New big pipe placing is "a lot better", elbows are fine.
- Station 2 and both towers at station 3 ran after workarounds.

# Batch 2: stations 4, 5 and 6

## Broken
- [x] **24. Cooling tower door can't be shut** (00.50.34). Once open, the doorway has almost nothing to click, only a thin strip on the floor, and the open door itself has no hitbox at all.
- [x] **25. Cooling tower: can't walk in, and the inside is a mess** (00.49.51 to 00.50.07). Pipes stick out of the water and invisible edges block the way.
      **Trey's decision: no door and no inside on the cooling tower.** Put the packing in by clicking the tower from outside.
- [x] **26. Shaft end flickers on the Chiller Skid** (00.46.27 to 00.46.31). Two flat faces at the same spot fight each other: the turning shaft and a dark disc on the machine. Move the disc back. Check every machine with a shaft.

## Confusing
- [x] **27. Heat exchanger: both outlets say "Outlet: product"** (00.48.47, 00.48.50). Top = steam, end = the cooled gas. Say so before it runs. Same for every machine with more than one outlet (gas separator, amine, glycol).
- [x] **28. Heat exchanger: nobody can tell what it is for.** Goggles should say it in one line: cools hot furnace gas with water and makes steam.
- [x] **29. Heat exchanger: inlets sit in odd spots.** Put hot side and water side where one expects them. Inlets stay where they are, but every flange now has its name over it.
- [x] **30. Names:** the item you place should be called "Heat Exchanger Foundation", "Chiller Skid Foundation" and so on.

## Simpler
- [x] **31. No Tower Hatch on small machines.** A little skid has no need for a door. (Has one now: chiller skid, chiller train, separator, expander, vaporizer, treatment, electrolyzer.)

## Test world
- [x] **32. Station 5:** the hopper builds the cooling tower one piece at a time and looks stuck. Say on the sign that it is slow, or speed it up.
- [x] **33. Station 5:** the two Deployers confuse. Say on the sign why they are there, or drop them. Building by hand is what Trey prefers. One Deployer now, with its own sign.

## Works
- Chiller Skid and heat exchanger built from parts, heat exchanger without a door, self-building machines, crafting a foundation.

# Batch 3: stations 7 to 11

- [x] **34. Valve: a pump behind it could not pull through** (00.59.19 to 01.01.10). An open valve is now like a piece of pipe: the pump can stand before it or behind it. Same for the Metering Valve and the Manifold.
- [x] **35. Manifold: nobody could tell what it does.** The station now fills three tanks from one pump, slowly enough to watch.
- [x] **36. Linking things to the control room.** Click the first line on the START page: it links everything within 32 blocks. Tanks still need a Tank Transmitter on their side.
- [x] **37. No Tank Transmitter in the chest** at station 7.
- [x] **38. Tank Transmitter looks wrong in the hand** (00.55.05).
- [x] **39. Flare control box flickers** (00.56.39, 00.57.10). A pipe flange sat inside it.
- [x] **40. Open end of a pipeline looks broken** (01.03.19, 01.03.26). It has a proper face now.
- [x] **41. Pipeline joints and bolts too close together.** A joint every 8 blocks instead of 4, bolts further apart.
- [ ] **42. Should the pipeline also work as an ordinary pipe?** Trey's idea, not done.

# Found by Claude while playing it
- [x] A pump put down before the pipe was finished flooded the floor with crude. The Creative Pump waits until the line is closed.
- [x] A big pump clicked a block beside its gap said "Needs room". Now it slides in between the two pipes.
- [x] Finished machines were called "Foundation" when looked at.
- [x] In-game tutorials and the wiki still showed doors and self-pumping.
