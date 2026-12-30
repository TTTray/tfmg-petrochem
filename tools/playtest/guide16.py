# ---- 16: everything at once, and all of it runs
x=SX(16); wipe(x,x+62,y=-12); c(f"fill {x} -61 -32 {x+62} -61 -4 minecraft:smooth_stone")
for n,rings,dx in ((3,20,3),(4,26,13),(5,38,24)): tw(f"@unit tower {n} {x+dx} -60 -27 {rings} 3 5 6 head"); tw(f"runtower {x+dx} -60 -27 tfmgpetro:hot_crude_oil minecraft:water")
tw(f"@unit QUENCH 8 {x+36} -60 -27 south"); tw(f"runtower {x+36} -60 -27 tfmgpetro:hot_light_charge_gas minecraft:water")
for k,n,dx,dz in (("FURNACE",3,53,-22),("COOLING",2,5,-12),("TRAIN",1,19,-12),("COLDBOX",1,29,-12),("EXCHANGER",1,40,-12),("SEPARATOR",1,49,-12),("ELECTROLYZER",1,58,-12)): tw(f"@unit {k} {n} {x+dx} -60 {dz} south"); tw(f"plumb {x+dx} -60 {dz}")
sb(x+60,-60,-6,"powergrid:creative_voltage_source[facing=north]"); tw(f"@w volts 240 {x+60} -60 -6"); tw(f"join {x+60} -60 -6 {x+58} -60 -12")
