# Field.pack encodes gas 90 and tight shale. Seed it before the first well tick.
# ---- 13: a finished well in shale with its skid, and one beside it that was never fracked
x=SX(13); wipe(x,x+30,y=-36); wx,wz=x+5,-24
def well(ax,az):
    sb(ax,-64,az,P+"tapped_reservoir"); c(f"fill {ax} -63 {az} {ax} -61 {az} {P}well_casing"); sb(ax,-60,az,P+"wellhead[facing=south]{Field:88576,Bottom:-64}")
    pump(ax,-60,az+1,"south"); c(f"fill {ax-1} -60 {az+2} {ax+1} -56 {az+4} create:fluid_tank")
well(wx,wz); well(x+26,-12)
# the skid: interface, three pump heads, mixer, clutch, motor, all on one shaft
c(f"fill {x+9} -61 {wz-1} {x+16} -61 {wz+1} minecraft:stripped_spruce_wood[axis=x]")
sb(x+10,-60,wz,P+"frac_interface[facing=west]")
for i in (1,2,3): sb(x+10+i,-60,wz,P+"frac_pump[facing=south]")
sb(x+14,-60,wz,P+"frac_mixer[facing=south]"); sb(x+15,-60,wz,"create:clutch[axis=x,powered=true]"); motor(x+16,-60,wz,"west",256)
sb(x+15,-60,wz+1,"minecraft:lever[face=wall,facing=south,powered=true]")
ctank(x+14,-59,wz,"minecraft:water"); ctank(x+14,-60,wz-1,"tfmgpetro:ethylene_glycol")
sb(x+14,-60,wz+1,"minecraft:barrel[facing=up]{Items:["+",".join(f'{{Slot:{i}b,id:"minecraft:sand",count:64}}' for i in range(27))+"]}")
c(f"fill {x+10} -59 {wz-1} {x+11} -54 {wz} create:fluid_tank"); c(f"fill {x+10} -60 {wz-1} {x+11} -60 {wz-1} minecraft:stripped_spruce_wood[axis=y]")
mark(HIT,x+15,wz+2)
step(1,x+17,wz+3,"Flip the lever. All of it starts to turn",rot=0,at=(x+15,-58.7,wz+1))
step(2,x+9,wz+3,"The arm reaches to the well")
step(3,x+3,wz+6,"Goggles on the wellhead: how far is it?",at=(wx,-58.6,wz))
step(4,x+7,wz+6,"Wait 2–3 min. Gas fills the tank",at=(wx,-54.6,wz+3))
step(5,x+23,-7,"This well was never fracked: no gas at all",at=(x+26,-58.6,-12))
note(x+12,wz+3,"PUMP HEADS","three of them, fewer are too slow")
note(x+14,wz+3,"MIXER","water, glycol and sand touch it")
note(x+11,-8,"WHAT COMES BACK","dirty water, in the tank on the skid")
chest(x+18,-6,["create:goggles","create:wrench"])
