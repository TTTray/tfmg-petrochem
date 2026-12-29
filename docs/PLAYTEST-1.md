# First playtest by the owner, Dec 28 2026 (0.8.54)
Screenshots: ~/Games/petro-test/game/screenshots/2026-12-28_*.png. "This mod is not usable in its current state. So fix it."

## Blockers
- [x] TOWER: could not work out how to get products out, pipes seem not to connect; it says "Full of Kerosene" with 57 mB (12.31, 12.36). Idea of his: each tray has its own pipe output. "I don't know what the best way is, make it work."
- [x] BIG PIPE: does not attach to a tank (12.30, 12.38), 512 B in each piece ("a lag machine", "supposed to be a pipe, not a tank"), does not flow. Looks good. Maybe just a visual large pipe that flows more.
- [x] Machines: nowhere to see where rotation goes in (cooling tower 12.48, cold box 13.31). Hitboxes are full blocks: must be the real shape, climbable ("goes for everything").
## Faults
- [x] Cooling tower: pipe sits inside the machine (12.48); walk in through the open door. Cold box: pipe sunk in the side (13.31).
- [x] Tower heads stay single blocks on a finished tower (13.22.35, 13.22.49).
- [x] Generator: shaft at the back as well.
- [x] Cable tray: texture under and at ends (13.26), should lie on the ground.
- [x] Pipeline: item in hand and inventory (13.18).
- [x] Sneak + click on any tank opens the DCS link window: wants a transmitter to put on tanks, must not touch other parts of Create.
- [x] Heat exchanger needs no door. Transformer and generator foundations too cheap.
- [x] Remove the loading arm.
- [x] (was the tripped breaker, motor to motor works) Power Grid: motor wired on from another motor got nothing (13.11).
- [x] Drill: piston should stand higher (10 stems), whole string came up again.
## DCS (likes it a lot, too complex)
- [x] group by unit; simple rules from the plant page (click a tank: if high, then); valve open but no flow not recognised (12.57); clutch / redstone link; own plant name; drawn pipes do not line up.
## Wishes
- [x] 5x5 cabin furnace, a simple small distillation first, a test of the power system at high load, big between-bearings pumps with a pipe that fits.
- [ ] later: Claude programs the plant from a picture.
## Test world
- [x] rail of station 15 runs through the towers of 16; boards 7 and 9 garbled; freight not in this pack for now.
Liked: motors, wires, trips and start-up surge, metering valve, flares, trends, pylons, foundations recipes, pipeline look and placing.

## After 0.8.56 (Dec 28): "why is there no motor input?"
- [x] Shaft bearing on every tower (north west corner of the base) and furnace (front). Without rotation a quarter of the rate, a tower then pushes nothing out.
- [x] Loads so that a whole refinery takes about one 5 x 5 turbine. SU per RPM: tower (48 + 24 a tray) x 1 / 1.5 / 2 for 3 / 4 / 5 wide, furnace section 256 (big one 768), cooling cell 128, chiller 384, train section 768, cold box 1152. Config [units] load, withoutRotation.
- [x] Generators share a duct evenly (offer()), and give all their shaft allows at full load.
