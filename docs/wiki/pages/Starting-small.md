# Starting small with TFMG's vats

Every step of the refinery also runs in TFMG's own chemical vat and distillation tower. This is the cheap way in, and the backup if you do not want to build big. The real thing is in [Build the refinery](Getting-started).

Each stage works by itself, so stop wherever you like.

## Before you begin

You need the usual TFMG basics:

- **Steel**, from TFMG's blast furnace. Most blocks here are steel.
- **Heavy plates**: a steel ingot pressed three times. Put a press over a belt loop or line up three presses. You will use a lot of these.
- **Crude oil** from a pumpjack.
- **Blaze burners** for heat, and TFMG's **chemical vat** and **distillation tower**.

## Stage 1: store it

Put a [Large Steel Tank](Tanks) next to your pumpjack. One block costs about one steel and holds 8 buckets. A 5 x 5 x 5 tank takes 125 blocks and holds 1,000 buckets.

![A dyed tank with a level gauge](img/tank.webp)

## Stage 2: fuels

1. **Stabilize the crude.** Build a vat with a centrifuge and one burning blaze burner under it. 1000 mB of crude become 900 mB stabilized crude and 300 mB associated gas.
2. **Split the stabilized crude** in a distillation tower with 5 outputs: heavy oil, diesel, kerosene, naphtha and gasoline.
3. **Burn or flare the gas.** It heats fireboxes. If you do not need it, send it to a small [flare](Flares).

You now have diesel for engines and burners.

## Stage 3: the first cracker

1. Boil water into **steam** in a vat with heat 1.
2. Pipe **naphtha and steam** into a **fireproof vat** with heat 2. Leave the industrial mixer off.
3. Send the charge gas through the [tall towers](Refining) to get ethylene and propylene, which TFMG turns into plastic.
4. Feed ethane and propane back into the cracker.

![Steam cracking in a vat over burning blaze burners](img/cracking.webp)

## Stage 4: bring oil from far away

Lay a [pipeline](Pipelines). 32 pipes cost 6 steel, and it runs while nobody is near. Each line needs two terminals and one Between-Bearings Pump for every 500 blocks.

## Stage 5: run it from one place

Place a [Control Computer](Control-system) and link your tanks, motors and valves to it. Start with one rule: stop the feed when the tank is full.

## The harder parts

Most recipes are quick on purpose. These take a part that needs a small production line, and you only ever need a few of them:

| Part | Used in |
|---|---|
| **Steel mechanism** | Between-Bearings Pump, Large Between-Bearings Pump, Large Motor, Control Computer, Loading Arm, Flare Cap |
| **Electromagnetic coil** | Electric motors (2 for a small one, 4 for a medium, 6 for a large in all) |
| **Accumulator** | Battery Cabinet |
| **Electron tube** | Control system parts, Control Valve, Breaker Panel |
