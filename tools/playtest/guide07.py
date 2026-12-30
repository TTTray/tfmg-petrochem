# ---- 7: beside the one to link by hand stands one that is finished and runs
x=SX(7); a=x+23
c(f"fill {a} -60 -28 {a+7} -56 -12 air",f"fill {a} -61 -28 {a+7} -61 -12 minecraft:light_blue_concrete")
for wx,am in ((a,185000),(a+4,50000)): c(f"fill {wx} -60 -26 {wx+2} -58 -24 create:fluid_tank"); tw(f"fluid {wx} -60 -26 tfmg:diesel {am}")
def ipipe(px,py,pz,d): sb(px,py,pz,"create:fluid_pipe[%s,up=false,down=false]"%",".join(f"{n}={'true' if n[0] in d else 'false'}" for n in ("north","south","east","west")))
ipipe(a+1,-60,-23,"ne"); sb(a+2,-60,-23,"create:mechanical_pump[facing=east]"); [ipipe(a+i,-60,-23,"ew") for i in (3,4)]; ipipe(a+5,-60,-23,"nw")
ipipe(a+5,-58,-23,"nw"); sb(a+4,-58,-23,"create:mechanical_pump[facing=west]"); [ipipe(a+i,-58,-23,"ew") for i in (3,2)]; ipipe(a+1,-58,-23,"ne")
sb(a+2,-60,-22,"create:cogwheel[axis=x]"); tw(f"@w motor SMALL {a+1} -60 -22 east 0"); sb(a+4,-58,-22,"create:cogwheel[axis=x]"); tw(f"@w motor SMALL {a+5} -58 -22 west 0")
sb(a+3,-60,-19,"powergrid:creative_voltage_source[facing=north]"); tw(f"@w volts 240 {a+3} -60 -19"); tw(f"join {a+3} -60 -19 {a+1} -60 -22"); tw(f"join {a+3} -60 -19 {a+5} -58 -22")
for wx in (a+1,a+5): sb(wx,-59,-23,P+"tank_level_gauge[facing=south]")
for i in (1,2): sb(a+3+i,-60,-15,P+"lcd_panel[facing=south]"); sb(a+3+i,-59,-15,P+"lcd_panel[facing=south]")
PROG='rule "Over to the right"|when TK-1 > 80|set M-1 128|set M-2 0|end||rule "And back again"|when TK-2 > 80|set M-1 0|set M-2 128|end||rule "Left one is full"|when TK-1 > 85 for 3s|alarm high "TK-1 at {TK-1.level}%"|end'
tw(f"ready {a+3} -60 -15 Ready_made TK-1@{a+1},-59,-23;TK-2@{a+5},-59,-23;M-1@{a+1},-60,-22;M-2@{a+5},-58,-22 {PROG}")
note(a+1,-13,"READY MADE","this computer is linked and runs"); note(a+5,-13,"TRY IT","BLOCKS: change 80 to 60, does it follow?")
