# Commands added to a fresh copy of the 0.8.60 guided save.
def inlet(px,py,pz,face,fluid):
    dx,dz={'north':(0,-1),'west':(-1,0),'east':(1,0),'south':(0,1)}[face]
    ctank(px-dx,py,pz-dz,fluid)
    pump(px,py,pz,face)

def outlet(px,py,pz,face):
    dx,dy,dz={'north':(0,0,-1),'west':(-1,0,0),'east':(1,0,0),'south':(0,0,1),'up':(0,1,0)}[face]
    sb(px+dx,py+dy,pz+dz,"create:creative_fluid_tank")
    pump(px,py,pz,face)

# 7. Standalone demonstration, independent of the player's valves and computer.
c("fill 273 -60 -20 282 -55 -11 air","fill 273 -61 -20 282 -61 -11 minecraft:polished_andesite",
  "fill 273 -60 -17 282 -56 -17 minecraft:deepslate_tiles",
  "fill 273 -56 -17 282 -56 -12 minecraft:smooth_stone_slab[type=top]",
  "fill 275 -56 -14 280 -56 -14 minecraft:sea_lantern")
inlet(275,-60,-20,"east","minecraft:water")
for q in [276,277]: sb(q,-60,-20,P+"control_valve[facing=east]")
outlet(278,-60,-20,"east")
tw("room")
note(274,-11,"LIVE ROOM","Click computer. Open PLANT")
note(277,-11,"TRY IT","Set CV-1 to 30 percent")
note(280,-11,"CHECK","CV-2 follows in one second")

# 11. Tank ends at -10. Driven booster then two pipe sections, leaving the terminal spot open.
for z in (-9,-8,-7,-6): sb(412,-60,z,"air")
sb(412,-60,-9,"create:mechanical_pump[facing=south]")
sb(413,-60,-9,"create:cogwheel[axis=z]")
motor(413,-60,-8,"north")
for z in (-8,-7): sb(412,-60,z,"create:fluid_pipe[north=true,south=true]")
mark(HERE,412,-6)
box(416,-6,"create:wrench","create:goggles","pipeline 320","pipeline_terminal 4","big_pump 2","large_pump","pipeline_tap 2","create:metal_girder 32","pipe_bridge 8","create:creative_motor 3","create:shaft 16","medium_motor","flow_meter 2","pressure_gauge 2","minecraft:yellow_dye 8")
note(410,-6,"BOOSTER","Pump first. Terminal on lime")

# 16. Clear prior test fixtures and the abandoned LNG tank shell before rebuilding.
wipe(576,645,y=-12)
def column(ax,az,n,r):
    tw(f"@unit tower {n} {ax} -60 {az} {r} 3 5 6 head")
    mid=(n-1)//2
    motor(ax,-60,az-1,"south")
    inlet(ax+mid,-59,az-1,"south","tfmg:crude_oil")
    inlet(ax+mid,-58,az-1,"south","minecraft:water")
    outlet(ax-1,-58,az+n//2,"west")
    tw(f"drain {ax} -60 {az}")
    for i in range(1,n-1):
        for j in range(1,n-1):
            sb(ax+i,-61,az+j,"create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}")

for n,r,ax in [(3,20,580),(4,26,588),(5,38,598)]: column(ax,-28,n,r)

def quench(ax,az,feed=True):
    tw(f"@unit QUENCH 8 {ax} -60 {az} south")
    tw(f"@unit fill 0 {ax} -60 {az} tfmgpetro:pyrolysis_fuel_oil 3000")
    motor(ax,-60,az-1,"south")
    if feed: inlet(ax+2,-59,az-1,"south","tfmgpetro:hot_heavy_charge_gas")
    inlet(ax+2,-58,az+5,"north","minecraft:water")
    outlet(ax-1,-58,az+2,"west")
    if feed: tw(f"drain {ax} -60 {az}")
quench(608,-28)
for k,n,ax,az in [('FURNACE',3,618,-24),('COOLING',3,580,-14),('TRAIN',2,595,-14),('COLDBOX',1,610,-14),('EXCHANGER',1,617,-14),('SEPARATOR',1,624,-8),('ELECTROLYZER',1,635,-8)]:
    tw(f"@unit {k} {n} {ax} -60 {az} south")
    tw(f"plumb {ax} -60 {az}")
sb(635,-60,-5,"powergrid:creative_voltage_source[facing=south]")
tw("@w volts 480 635 -60 -5")
for index,col in enumerate(["red","blue"]): wire((635,-60,-5),index,(635,-60,-8),index,col)
sb(584,-60,-6,"minecraft:lever[face=floor,facing=south]")
step(1,582,-6,"Flip to pause. Flip back to run")
step(2,586,-6,"Compare F3 and the running count")
step(3,596,-6,"Inspect fans, pipes and steam")
box(590,-6,"create:goggles","create:wrench")

# 18. No config changes. Let the player opt in on a disposable save.
wipe(748,778)
tw("tank 758 -60 -24 tfmg:diesel 65")
c("fill 754 -61 -26 766 -61 -17 minecraft:polished_blackstone")
box(755,-9,"create:goggles","minecraft:flint_and_steel","fire_extinguisher","fire_monitor","minecraft:water_bucket 4","tfmg:heavy_plate 4")
step(1,754,-12,"Check tank fire mode. Use SAFE")
step(2,757,-12,"Fill extinguisher with water")
step(3,760,-12,"Light diesel tank with flint")
step(4,763,-12,"Spray until the flames go out")
note(766,-12,"OFF MODE","Fires disabled. No ignition")
note(769,-12,"FULL MODE","Skip this test in FULL")
for num in (18,19):
    xx=SX(num)
    sign(xx+7,-2,["Return","to start"],go(0),wood="dark_oak")
    sign(6+(num-18)*3,-4,[str(num),"Fire drill" if num==18 else "Cracking"],go(num),wood="dark_oak")
    sb(9+2*(num-17),-60,-7,"minecraft:light_gray_concrete")
sign(693,-2,["18","Fire drill"],go(18))
sign(754,-2,["19","Cracking"],go(19))
exec(open("cracker.py").read())
