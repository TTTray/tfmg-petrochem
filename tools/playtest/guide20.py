"""0.8.64: what changes in the finished world of 0.8.63 (run by fixworld.sh), and station 20, towers from scratch. guide20.py > g20.txt, in the folder of guide.py"""
import io,contextlib,sys
with contextlib.redirect_stdout(io.StringIO()): exec(open("guide.py").read().split("# ---- boards")[0])
SX=lambda n: {17:684,18:728,19:800,20:880}.get(n) or at(n)
C.clear(); SIGNS.clear()
c("forceload add -16 -64 127 31","forceload add 728 -64 800 15","forceload add 864 -64 960 31")
def resign(x,y,z): c(f"setblock {x} {y} {z} air",f"execute positioned {x} {y} {z} run kill @e[type=minecraft:text_display,tag=guide,distance=..2.2]")
# blind flanges that were left on the towers: something is put in front of them and taken away again
for tx,tz in ((58,-24),(88,-18),(108,-20),(124,-20),(94,-20),(836,-22),(768,-24)):
    for y in (-59,-58): c(f"fill {tx} {y} {tz-1} {tx+3} {y} {tz-1} minecraft:barrier replace air",f"fill {tx} {y} {tz-1} {tx+3} {y} {tz-1} air replace minecraft:barrier")
# ---- 1: two corners are enough
x=36; resign(x+10,Y,-9); step(1,x+10,-9,"Tower Bases on two opposite corners")
# ---- 18: the heavy gas goes on into a tower of its own kind
q,t=755,768
c(f"fill {q+6} -49 -23 {q+8} -46 -21 air",f"fill {t} -60 -24 {t+3} 6 -21 air",f"fill {t} -60 -28 {t+3} -56 -25 air",f"fill {t} -60 -20 {t+3} -56 -18 air",f"fill {t+4} -60 -24 {t+6} 6 -21 air")
tw(f"@unit tower 4 {t} -60 -24 50 3 0 5 head"); tw(f"runtower {t} -60 -24 tfmgpetro:heavy_charge_gas tfmgpetro:chilled_coolant")
c(f"setblock {t+1} -59 -25 air",f"setblock {t+1} -59 -26 air")
pump(q+5,-48,-22,"east"); FULL=True; leg("steel","orange",(q+6,-48,-22),(q+12,-48,-22)); FULL=False
c(f"fill {q+6} -61 -22 {q+12} -61 -22 minecraft:smooth_stone")
resign(t+2,Y,-15); step(4,t+2,-15,"Heavy gas comes in up there. 5 products out?",at=(t+2,-56,-19))
# ---- 20: towers from scratch
x=SX(20); c(f"fill {x} -61 -32 {x+62} -61 -4 minecraft:smooth_stone",f"fill {x} -61 -3 {x+62} -61 -3 minecraft:yellow_concrete")
text(20,"Build towers from scratch",["What you put INSIDE decides what tower it is:","Tower Trays: oil. Spray Rings: hot furnace gas.","Packing: Amine Tower. Drying Packing: Glycol Tower.","Press U on any of them: JEI shows rings and layers."])
goodbad(20); sb(9+(20-1)%8*2,-58-(20-1)//8,-7,"minecraft:light_gray_concrete"); sign(8+(20-1)%8*2,-6,["20","Towers from","scratch"],go(20),y=Y,wood="dark_oak",wall="south")
a=x+13 # an Amine Tower, everything for it waits
mark(HERE,a,-20,a+3,-17)
ctank(a+1,-59,-22,"tfmgpetro:sour_gas"); pump(a+1,-59,-21,"south"); ctank(a+2,-58,-22,"tfmgpetro:steam"); pump(a+2,-58,-21,"south"); motor(a,-60,-21,"south",256)
c(f"fill {a-3} -60 -17 {a-3} -44 -17 minecraft:white_concrete"); sb(a-3,-43,-17,"minecraft:lime_concrete"); number(a-2.5,-41.6,-16.5,"17 RINGS","green",1.2)
step(1,a-3,-13,"Tower Bases on two opposite corners")
step(2,a-1,-13,"Hold Shells: click base, then the rim. 17 rings")
step(3,a+1,-13,"Door: 2 Hatches, one on the other. Go in")
step(4,a+3,-13,"Packing: click wall, 5 layers, 3 blocks apart")
step(5,a+5,-13,"Head on top. Bolt the door with a wrench")
step(6,a+7,-13,"Hold an Output: 3 green boxes. Fill them")
step(7,a+9,-13,"Click the wall with 4 buckets of Amine Solution")
note(a+11,-13,"DONE WHEN","goggles say: Runs. Sour Gas and Steam wait")
box(a+3,-9,"create:wrench","create:goggles","tower_base 16","tower_shell 200","tower_hatch 2","packing 20","tower_head","tower_outlet 3","amine_solution_bucket 4","minecraft:scaffolding 64","minecraft:ladder 32","creative_pump 4","tfmg:steel_pipe 16")
b=x+36 # whatever one likes
mark(HERE,b,-22,b+4,-18); motor(b,-60,-23,"south",256)
step(1,b-2,-13,"FREE BUILD: 3 x 3, 4 x 4 or 5 x 5, your choice")
step(2,b,-13,"Put in Trays, Spray Rings or Drying Packing")
step(3,b+2,-13,"Goggles tell you the next step. Clear?")
note(b+4,-13,"FEEDS","Creative Pumps and tanks are in the chest")
box(b+2,-9,"create:wrench","create:goggles","tower_base 25","tower_shell 512","tower_hatch 2","tower_tray 90","spray_ring 54","drying_packing 36","tower_head 2","tower_outlet 6","steel_catwalk 8","minecraft:scaffolding 64")
box(b+5,-9,"creative_pump 12","create:creative_fluid_tank 12","create:creative_motor 4","ethylene_glycol_bucket 4","pyrolysis_fuel_oil_bucket 2","sweet_gas_bucket","hot_light_charge_gas_bucket","tfmg:crude_oil_bucket","minecraft:water_bucket","chilled_coolant_bucket","steam_bucket")
if BAD: print("TOO LONG:",*BAD,sep="\n",file=sys.stderr)
for g in SIGNS: c(f"execute unless block {g[0]} {g[1]} {g[2]} #minecraft:signs run say MISSING SIGN {g[0]} {g[1]} {g[2]}")
c("forceload remove -16 -64 127 31","forceload remove 728 -64 800 15")
print("\n".join(C))
