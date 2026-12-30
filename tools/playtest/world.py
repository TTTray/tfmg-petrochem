"""Writes the console commands that build the test world. python3 world.py > cmds.txt"""
import json
Y=-60; C=[]; P="tfmgpetro:"
def c(*x): C.extend(x)
def sb(x,y,z,b): c(f"setblock {x} {y} {z} {b}")
def tw(s): c("tw "+s)
def motor(x,y,z,f,rpm=256): sb(x,y,z,f"create:creative_motor[facing={f}]{{ScrollValue:{rpm}}}")
def ctank(x,y,z,f): sb(x,y,z,"create:creative_fluid_tank"); tw(f"fluid {x} {y} {z} {f} 1000")
def burners(x,z): 
    for a in (1,2):
        for b in (1,2): sb(x+a,-61,z+b,"create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}")
def full(i): return i if ":" in i else P+i
def chest(x,z,items,f="south",y=Y):
    """items: 'id n' split to stacks; several chests side by side if it needs them"""
    s=[]
    for it in items:
        i,_,n=it.partition(" "); n=int(n or 1); m=1 if any(w in i for w in ("wrench","goggles","bucket","tablet","scanner","extinguisher","multimeter","cutter")) else 64
        while n>0: s.append((full(i),min(n,m))); n-=m
    for k in range(0,len(s),27):
        t=",".join('{Slot:%db,id:"%s",count:%d}'%(j,i,n) for j,(i,n) in enumerate(s[k:k+27]))
        sb(x+k//27*2,y,z,f"minecraft:chest[facing={f}]{{Items:[{t}]}}")
def board(x,z,title,lines,w=300,scale=1.0,yaw=0,y=Y+0.3):
    t=[{"text":title+"\n","color":"gold","bold":True}]
    for l in lines: t.append({"text":("\n" if l[:1]!="-" else "\n")+l.lstrip("-"),"color":"gray" if l[:1]=="-" else "white"})
    j=json.dumps(["",*t],ensure_ascii=False).replace("\\","\\\\").replace("'","\\'")
    c(f"summon minecraft:text_display {x} {y} {z} {{text:'{j}',line_width:{w},alignment:\"left\",background:-872415232,Rotation:[{yaw}f,0f],Tags:[\"petrotest\"],brightness:{{sky:15,block:15}},view_range:0.6f,transformation:{{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[{scale}f,{scale}f,{scale}f]}}}}")
def sign(x,z,text,cmd,rot=0,y=Y,wood="oak",wall=None):
    t=[json.dumps({"text":a,"bold":True}) for a in text]+['""']*(4-len(text))
    if cmd: d=json.loads(t[0]); d["clickEvent"]={"action":"run_command","value":cmd}; t[0]=json.dumps(d)
    t=",".join("'"+a.replace("'","\\'")+"'" for a in t)
    b=f"minecraft:{wood}_wall_sign[facing={wall}]" if wall else f"minecraft:{wood}_sign[rotation={rot}]"
    sb(x,y,z,f'{b}{{is_waxed:1b,front_text:{{messages:[{t}],has_glowing_text:1b,color:"white"}}}}')

STEP=36
NAMES={1:"Build a tower",2:"Open the door",3:"Pipe a tower",4:"Build machines",5:"Machine builds itself",6:"Craft foundations",7:"Control room",8:"Wires",9:"Measuring",10:"Flares",11:"Pipeline",12:"Drill a well",13:"Frack a well",14:"Gas plant",15:"Train freight",16:"Everything at once"}
at=lambda n: n*STEP
go=lambda n:f"/tp @s {at(n)+8}.5 -60 5.5 180 5"
c("gamerule sendCommandFeedback false","gamerule doDaylightCycle false","gamerule doWeatherCycle false","gamerule doMobSpawning false","gamerule doTraderSpawning false","gamerule doPatrolSpawning false","gamerule keepInventory true","gamerule spawnRadius 0","time set 5000","weather clear","defaultgamemode creative","setworldspawn 8 -60 5 180")
def forced(on):
    r=[]
    for x in range(-32,17*STEP+64,256): r.append(f"forceload {on} {x} -64 {min(x+255,17*STEP+63)} 47")
    return r
START=list(C); C.clear()

def pad(n,title,lines,wide=30,w=300):
    x=at(n)
    c(f"fill {x} -61 -32 {x+wide} -61 -3 minecraft:smooth_stone",f"fill {x} -61 -3 {x+wide} -61 -3 minecraft:yellow_concrete")
    board(x+2.5,-3.4,f"{n}. {title}" if n else title,lines,w)
    if n:
        sign(x+6,-2,["Next","station"],go(n+1) if n<16 else "/tp @s 8 -60 5 180 0",wood="dark_oak"); sign(x+7,-2,["Back to","the start"],"/tp @s 8 -60 5 180 0",wood="dark_oak")
        sign(x+8,-2,["SURVIVAL","mode"],"/gamemode survival @s",wood="spruce"); sign(x+9,-2,["CREATIVE","mode"],"/gamemode creative @s",wood="spruce")
    return x
for a in range(-32,17*STEP+64,32): c(f"fill {a} -61 -2 {a+31} -61 7 minecraft:gray_concrete")

# ---- 0 start
x=pad(0,"TFMG: Petrochemical Works 0.8.39, test world",["Click a sign to go to a station. Start with 1 to 5.","Every station has a board, a chest with all it needs,","and mostly a finished one next to it.","","Is it fun or a chore? Is anything unclear or ugly?","That is worth more than a list of bugs.","","-Broke something? Close the game and start it with","-the option for a fresh world."],w=330)
for i in range(1,17):
    k=(i-1)%8; h=(i-1)//8
    sb(x+7+k*2,Y+1-h,-6,"minecraft:smooth_quartz") if False else None
c(f"fill {x+8} -60 -7 {x+23} -57 -7 minecraft:light_gray_concrete")
for i in range(1,17):
    k=(i-1)%8; h=(i-1)//8; words=NAMES[i].split(" "); l=[str(i)]; cur=""
    for q in words:
        if len(cur+" "+q)>13 and cur: l.append(cur); cur=q
        else: cur=(cur+" "+q).strip()
    l.append(cur); sign(x+8+k*2,-6,l[:4],go(i),y=Y+2-h*1,wood="dark_oak",wall="south")
chest(x+8,-4,["create:wrench","create:goggles","minecraft:bread 32"])

# ---- 1 build a tower
x=pad(1,"Build a distillation tower",["1. Lay 16 Tower Bases on the green square (4 x 4).","2. Shells round the edge. Then click the TOP of the wall","   with a stack in hand: a whole ring each time. 14 rings.","3. Click the wall with a Hatch, a second one above it.","4. Go in. Click the wall with a Tray for the first one,","   then a tray for the next, 5 layers.","5. Come out, bolt the door with a wrench.","6. Click the top with a Tower Head.","","Does it say Distillation Tower with goggles on?","-The heaters are under the green square already."],w=330)
sb(x+12,-61,-14,"minecraft:lime_concrete"); c(f"fill {x+12} -61 -14 {x+15} -61 -11 minecraft:lime_concrete"); burners(x+12,-14)
burners(x+22,-24); tw(f"@unit tower 4 {x+22} -60 -24 14 3 5 4 head tfmg:crude_oil")
for h in (1,2): sb(x+23,Y+h,-21,P+"tower_hatch")
c(f"tw @unit door BOLTED {x+23} -59 -21")
chest(x+18,-6,["create:wrench","create:goggles","tower_base 20","tower_shell 200","tower_hatch 4","tower_tray 28","tower_head 4","minecraft:scaffolding 64"])

# ---- 2 door
x=pad(2,"Open the door of a running tower",["1. Goggles on, look at the tower: is it running?","2. Take the bar off the door with a wrench.","3. Open it. Stand back: it all pours out and stops.","4. Shut it again before 8 seconds: the rest stays in.","5. Bolt it, then click the wall with an empty hand","   to start it again.","","Does the spill look right? Does it leave a mess?"])
burners(x+16,-18); tw(f"@unit tower 4 {x+16} -60 -18 14 3 5 4 head tfmg:crude_oil")
for h in (1,2): sb(x+17,Y+h,-15,P+"tower_hatch")
tw(f"@unit door BOLTED {x+17} -59 -15"); LATE=[f"tw drain {x+16} -60 -18",f"tw feed {x+16} -60 -18",f"tw fluid {x+18} -55 -20 tfmg:crude_oil 1000",f"tw @unit feed 0 {x+16} -60 -18 tfmg:crude_oil minecraft:water"]
chest(x+12,-6,["create:wrench","create:goggles"])

# ---- 3 pipes
x=pad(3,"Pipe a tower by hand",["The tower is finished, the big tank is full of crude oil.","1. Bring the crude to the tower with BIG steel pipes.","   Click a flange or the wall, the pipe starts on it.","2. Bring the products to the four small tanks with","   ordinary pipes and pumps. Low is heavy, high is light.","3. Dye a line. Does the whole line change?","","Do the pipes join well at the tower? Does it flow?","-Creative motors turn the pumps."])
burners(x+16,-20); tw(f"@unit tower 4 {x+16} -60 -20 14 3 5 0 head"); tw(f"tank {x+4} -60 -30 tfmg:crude_oil 90")
for i in range(4): c(f"fill {x+25} -60 {-28+i*6} {x+26} -58 {-27+i*6} create:fluid_tank")
chest(x+14,-6,["create:wrench","create:goggles","steel_main 64","water_main 64","create:fluid_pipe 128","create:mechanical_pump 16","create:cogwheel 16","create:large_cogwheel 8","create:shaft 64","create:creative_motor 6","control_valve 2","flow_meter 2","pipe_label 4","minecraft:red_dye 8","minecraft:blue_dye 8","minecraft:scaffolding 64"])

# ---- 4 machines
x=pad(4,"Build machines from their parts",["1. Put down the Chiller Skid. Leave room behind it.","2. Hold a part: green outlines show where it goes.","   Click the machine with it.","3. The hatch goes on last. Bolt it with a wrench.","4. Now the Heat Exchanger: it wants 2 Tube Bundles","   inside, through the open door.","5. Then a Cooling Tower: click it with stacks of shell.","","Is it clear what is missing? Finished ones are behind."])
for i,(k,dx) in enumerate((("CHILLER",6),("EXCHANGER",14),("COOLING",20))): tw(f"@unit {k} 1 {x+dx} -60 -22 south")
for dx in (8,15,21): c(f"fill {x+dx} -61 -11 {x+dx} -61 -11 minecraft:lime_concrete")
chest(x+14,-5,["create:wrench","create:goggles","chiller","heat_exchanger","cooling_tower","chiller_train","cabin_furnace","drum 10","compressor 4","control_panel 3","tube_bundle 8","industrial_fan 2","burner 4","packing 8","tower_shell 256","tower_hatch 8"])

# ---- 5 itself
x=pad(5,"A machine that builds itself",["1. Flip the lever on the left: the hopper feeds the","   foundation with all its parts, the door too.","2. The same on the right: a cooling tower, one minute.","3. Now try it with Create Deployers, from the chest.","   Nobody has tested that yet.","","Does it finish without you touching it?"])
def auto(px,kind,items):
    tw(f"@unit site 0 {px} -60 -14 south 0 0 {kind}")
    sb(px,-60,-13,"minecraft:hopper[facing=north,enabled=false]"); sb(px+1,-60,-13,"minecraft:lever[face=floor,powered=true]"); chest(px,-13,items,y=-59)
auto(x+10,"CHILLER",["drum 2","compressor","control_panel","tower_hatch 2"])
auto(x+18,"COOLING",["tower_shell 128","industrial_fan","tower_hatch 2","packing 8"])
chest(x+25,-5,["create:wrench","create:goggles","create:deployer 4","create:andesite_casing 16","create:shaft 16","create:cogwheel 8","create:creative_motor 2","create:depot 2","create:andesite_funnel 4","chiller 2","gas_separator","drum 6","compressor 2","control_panel 2","packing 4","tower_hatch 6"])

# ---- 6 crafting
x=pad(6,"Craft a foundation",["1. Look up the Chiller Skid in JEI (press R).","2. Build its shape with Mechanical Crafters and let","   them turn. The chest has crafters and materials.","3. Try the Heat Exchanger and the Cooling Tower.","","Fun, or too much work for one foundation?","Too dear, too cheap?"])
c(f"fill {x+10} -60 -16 {x+20} -60 -16 minecraft:polished_andesite")
chest(x+14,-6,["create:mechanical_crafter 30","create:cogwheel 16","create:large_cogwheel 8","create:shaft 64","create:creative_motor 2","create:wrench","tfmg:steel_truss 64","tfmg:heavy_plate 64","tfmg:steel_ingot 64","tfmg:steel_block 32","create:fluid_pipe 64","minecraft:lever 2"])

# ---- 7 control room
x=pad(7,"Control room (DCS)",["At the back: a full tank, a motor with a pump,","a valve and an empty tank. And a flare.","1. Place the Control Computer. Note its code.","2. SNEAK + click both tanks, the valve, the motor and the","   flare with EMPTY hands. Type the code and a tag.","3. Place desks and LCD panels, link them as well.","4. Set the valve, stop the motor, draw the pipes.","5. Press Write it for me, then the red button.","6. Use the tablet from another station.","","Can you find your way round without the wiki?"],w=330)
def small(px,pz,fl,am,h=3):
    c(f"fill {px} -60 {pz} {px+2} {-61+h} {pz+2} create:fluid_tank"); LATE.append(f"tw fluid {px} -60 {pz} {fl} {am}")
small(x+10,-26,"tfmg:diesel",20000); small(x+14,-26,"tfmg:diesel",170000)
PIPE="create:fluid_pipe[north=%s,south=%s,east=%s,west=%s,up=false,down=false]"
def pipe(px,py,pz,d): sb(px,py,pz,PIPE%tuple("true" if k in d else "false" for k in "nsew"))
pipe(x+15,-60,-23,"ns"); pipe(x+15,-60,-22,"nw"); pipe(x+14,-60,-22,"ew"); sb(x+13,-60,-22,"create:mechanical_pump[facing=west]"); sb(x+12,-60,-22,P+"control_valve[facing=west]"); pipe(x+11,-60,-22,"ne"); pipe(x+11,-60,-23,"ns")
sb(x+13,-60,-21,"create:cogwheel[axis=x]"); tw(f"@w motor SMALL {x+14} -60 -21 west 128"); sb(x+14,-60,-20,P+"battery_cabinet[facing=south]"); tw(f"@w charge 100 {x+14} -60 -20")
sb(x+22,-60,-24,P+"flare_base[facing=south]"); [sb(x+22,-60+i,-24,P+"flare_hull") for i in range(1,7)]; sb(x+22,-53,-24,P+"flare_cap")
def flarefeed(px,pz,fl):
    sb(px-2,-60,pz,"create:mechanical_pump[facing=east]"); ctank(px-3,-60,pz,fl); sb(px-2,-60,pz+1,"create:cogwheel[axis=x]"); motor(px-3,-60,pz+1,"east",256)
flarefeed(x+22,-24,"tfmg:propane")
chest(x+14,-6,["control_computer","control_desk 3","lcd_panel 15","control_tablet","control_box 2","flow_meter 2","alarm_lamp 4","siren","light_post 2","create:goggles","create:wrench","breaker_panel"])

# ---- 8 wires
x=pad(8,"Hook up Power Grid wires",["Voltage source, breaker, battery, motors: not wired yet.","1. Hold a wire, click a red terminal, then the next red.","   The same for blue. Source, breaker, then the rest.","2. Click the breaker: switch it, set where it trips.","3. Do the motors turn? Click one, set its speed.","4. Click with goggles on: volts, watts, amps.","5. Overload it on purpose with the breaker at 20 A.","","Are the terminals easy to hit?"])
sb(x+8,-60,-14,"powergrid:creative_voltage_source[facing=south]"); tw(f"@w volts 240 {x+8} -60 -14"); sb(x+12,-60,-14,P+"feeder_breaker[facing=south]"); sb(x+15,-60,-19,P+"battery_cabinet[facing=south]")
tw(f"@w motor SMALL {x+17} -60 -14 south 128"); tw(f"@w motor MEDIUM {x+21} -60 -14 south 128"); tw(f"@w motor LARGE {x+27} -59 -14 south 128")
chest(x+14,-6,["powergrid:insulated_copper_wire 64","powergrid:wire 64","powergrid:wire_cutter","powergrid:multimeter","powergrid:voltage_gauge","powergrid:current_gauge","power_pylon 2","power_cable 64","electrolyzer","light_post 2","create:goggles","create:wrench","minecraft:red_dye 4","minecraft:blue_dye 4"])

# ---- 9 valves
x=pad(9,"Measuring and valves",["Rotation moves liquids, valves only let them pass.","1. Left: metering valve. Click it, set the buckets, press","   the button: exactly that much goes over.","2. Middle: control valve with a flow meter on top. Click","   the meter, set 20: it shuts the valve after 20 buckets.","3. Behind: the small Metering Pump. Click it, set 0.5 and","   press Run one now.","4. Right: a manifold. Wrench the side at the pump to an","   inlet, click an outlet to set its share.","","Do the numbers match what you see in the tanks?"],w=330)
def pumped(px,fl,am,what): # tank, pump, valve, tank along x at z -17
    c(f"fill {px} -60 -19 {px+2} -58 -17 create:fluid_tank"); LATE.append(f"tw fluid {px} -60 -19 {fl} {am}")
    sb(px+3,-60,-17,"create:mechanical_pump[facing=east]"); sb(px+3,-60,-16,"create:cogwheel[axis=x]"); motor(px+2,-60,-16,"east",256); sb(px+4,-60,-17,P+what); c(f"fill {px+5} -60 -19 {px+7} -58 -17 create:fluid_tank")
pumped(x+7,"tfmg:diesel",150000,"metering_valve[facing=east]"); sb(x+11,-60,-16,"minecraft:stone_button[face=floor]")
pumped(x+16,"tfmgpetro:jet_fuel",150000,"control_valve[facing=east]"); sb(x+20,-59,-17,P+"flow_meter[facing=south,wall=false]"); sb(x+20,-60,-16,"minecraft:lever[face=floor]")
ctank(x+14,-60,-26,"tfmgpetro:ethylene_glycol"); sb(x+15,-60,-26,P+"metering_pump[facing=east]"); motor(x+15,-60,-25,"north",128); sb(x+16,-60,-26,"create:fluid_tank")
ctank(x+27,-60,-20,"tfmg:gasoline"); sb(x+27,-60,-19,"create:mechanical_pump[facing=south]"); sb(x+26,-60,-19,"create:cogwheel[axis=z]"); motor(x+26,-60,-20,"south",128); sb(x+27,-60,-18,P+"manifold")
for dx,dz in ((-1,-18),(1,-18),(0,-17)): sb(x+27+dx,-60,dz,"create:fluid_tank")
chest(x+14,-6,["create:wrench","create:goggles","metering_valve","control_valve 2","metering_pump 2","manifold 2","sorting_valve","create:fluid_pipe 32","create:mechanical_pump 4","create:cogwheel 8","create:creative_motor 2","minecraft:comparator 2","minecraft:redstone 32","tank_level_gauge 4","flow_meter 2","pressure_gauge 2"])

# ---- 10 flares
x=pad(10,"Flares",["1. Both burn. Click one with an empty hand: settings.","2. The lever at the foot shuts the big one.","3. Redstone of 1 to 14 turns it down.","4. Dye it. Sneak + dye does one piece.","5. Set the flames to low in its window. Still good?","","Look at it again at night, and from far away.","-The signs on the right change day and night."])
def flare(px,pz,h,wide,fl):
    sb(px,-60,pz,P+"flare_base[facing=south]"); [sb(px,-60+i,pz,P+("flare_hull" if wide else "flare_stack")) for i in range(1,h)]; sb(px,-60+h,pz,P+"flare_cap")
flare(x+12,-20,16,True,0); flarefeed(x+12,-20,"tfmg:propane"); sb(x+12,-60,-18,"minecraft:lever[face=wall,facing=south]")
flare(x+22,-18,7,False,0); sb(x+21,-60,-18,"create:mechanical_pump[facing=east]"); ctank(x+20,-60,-18,"tfmg:lpg"); sb(x+21,-60,-17,"create:cogwheel[axis=x]"); motor(x+20,-60,-17,"east",128)
sign(x+20,-5,["NIGHT"],"/time set 18000"); sign(x+21,-5,["DAY"],"/time set 5000")
chest(x+14,-6,["flare_base","flare_stack 8","flare_hull 8","flare_cap 2","create:wrench","minecraft:red_dye 8","minecraft:white_dye 8","minecraft:redstone 32","minecraft:lever 4","create:analog_lever 2"])

# ---- 11 pipeline
x=pad(11,"Lay a pipeline",["Start: the full tank here. End: the empty tank 150","blocks behind you, at the red pole.","1. Terminal at the full tank, then pipes. One click","   fills a long stretch. Then a big pump, a terminal.","2. The motor turns the pump. Wrench: turns it round.","3. Does the oil arrive? Look with goggles.","4. Dye it, add a tap, put it on trestles.","","Is laying it quick, and does it look like Create?","-A sign over there brings you back."])
tw(f"tank {x+14} -60 -14 tfmg:crude_oil 95"); END=(x+14,156)
C2=[f"tw tank {x+14} -60 156 tfmg:crude_oil 0",f"fill {x+12} -60 154 {x+12} -48 154 minecraft:red_concrete"]
chest(x+20,-6,["create:wrench","create:goggles","pipeline 320","pipeline_terminal 4","big_pump 2","large_pump","pipeline_tap 2","pipe_trestle 32","pipe_bridge 8","create:creative_motor 3","create:shaft 16","medium_motor","flow_meter 2","pressure_gauge 2","minecraft:yellow_dye 8"])

# ---- 12 and 13 wells: the places come from the seed, the pad is where the oil is
WELL={12:None,13:None}
x=pad(12,"Drill a well",["A hill cut open, so that you see the string go down.","1. Up the ladder. Lever at the CLUTCH: it drills.","2. At the end of the stroke: lever at the GEARSHIFT,","   the piston comes back. Fill the gap with stems,","   lever back, and it goes on.","3. Through? Take the piston off, wellhead on top.","4. Gas in front, oil at the back?","","Does the table tell you what it is waiting for?"])
c(f"fill {x+11} -60 -20 {x+19} -48 -13 minecraft:stone"); c(f"fill {x+11} -47 -20 {x+19} -47 -13 minecraft:grass_block"); c(f"fill {x+11} -60 -12 {x+19} -47 -12 minecraft:glass")
c(f"fill {x+20} -60 -16 {x+20} -47 -16 minecraft:ladder[facing=east]")
sb(x+15,-46,-13,P+"drill_head"); sb(x+15,-45,-13,P+"drill_stem"); sb(x+15,-44,-13,P+"drill_stem")
sb(x+14,-46,-13,"create:metal_girder"); sb(x+14,-45,-13,P+"rotary_table[facing=east]"); motor(x+13,-45,-13,"east",256); sb(x+13,-46,-13,"create:metal_girder")
sb(x+14,-44,-13,"create:mechanical_pump[facing=down]"); sb(x+13,-44,-13,"create:cogwheel[axis=y]"); motor(x+13,-43,-13,"down",128); sb(x+14,-43,-13,"create:creative_fluid_tank"); LATE.append(f"tw fluid {x+14} -43 -13 tfmgpetro:drilling_mud 1000")
c(f"fill {x+11} -60 -20 {x+19} -59 -13 minecraft:bedrock",f"fill {x+15} -63 -13 {x+15} -61 -13 minecraft:dirt")
c(f"fill {x+15} -46 -16 {x+15} -44 -14 create:metal_girder")
sb(x+15,-43,-13,"create:mechanical_piston[facing=down,state=retracted,axis_along_first=false]")
for i in range(10): sb(x+15,-42+i,-13,"create:piston_extension_pole[facing=up]")
sb(x+15,-43,-14,"create:gearshift[axis=z]"); sb(x+15,-43,-15,"create:clutch[axis=z,powered=true]"); sb(x+16,-43,-15,"minecraft:lever[face=wall,facing=east,powered=true]"); sb(x+16,-43,-14,"minecraft:lever[face=wall,facing=east]"); motor(x+15,-43,-16,"south",64)
chest(x+20,-6,["seismic_scanner","drill_stem 64","drill_head 2","rotary_table","wellhead 2","create:goggles","create:wrench","create:shaft 16","create:creative_motor 2","create:mechanical_piston 2","create:piston_extension_pole 32","create:fluid_pipe 32","create:fluid_tank 16","create:mechanical_pump 4"])
x=pad(13,"Frack a well",["This well is in shale: nothing comes out yet.","1. Build a skid in front of it: 3 Pump Heads and a Mixer","   in a row on one shaft, the Interface at the end,","   looking at the well, within 8 blocks.","2. Sand in a barrel, water and glycol in tanks that touch","   the mixer.","3. The arm comes out by itself. Two minutes later:","   does gas flow?","","Clear enough without the wiki? It is the hardest one."],w=330)
sb(x+15,-61,-22,P+"well_casing"); sb(x+15,-60,-22,P+"wellhead[facing=south]"); LATE.append(f"tw @rig shale {x+15} -60 -22")
chest(x+20,-6,["frac_pump 4","frac_mixer","frac_interface","minecraft:barrel 2","minecraft:sand 640","create:creative_fluid_tank 2","minecraft:water_bucket","ethylene_glycol_bucket","create:fluid_tank 32","create:shaft 16","create:creative_motor 2","create:goggles","create:wrench","water_treatment","drum 3","packing 2","tower_hatch 2"])

# ---- 14 gas plant
x=pad(14,"Pipe a gas plant by hand",["All machines stand, nothing is connected.","1. Raw gas from the endless tank to the Separator.","2. Sour gas to the Amine Tower, sweet gas to the Glycol","   Tower, natural gas out.","3. The towers want a little steam and a first filling:","   amine solution, ethylene glycol. Both in the chest.","4. For more: turboexpander, cold box, LNG tank.","","Do the coloured rings tell you what goes where?","-Nobody has piped this by hand yet."],w=330)
ctank(x+4,-60,-10,"tfmgpetro:raw_gas")
for k,n,dx,dz in (("SEPARATOR",1,8,-14),("AMINE",1,12,-19),("GLYCOL",1,18,-19),("EXPANDER",1,26,-14),("COLDBOX",1,7,-24),("VAPORIZER",1,27,-20)): tw(f"@unit {k} {n if k not in('AMINE','GLYCOL') else 5} {x+dx} -60 {dz} south")
tw(f"@unit LNGTANK 1 {x+22} -60 -25 south")
chest(x+12,-6,["steel_main 64","water_main 64","create:fluid_pipe 192","create:mechanical_pump 24","create:cogwheel 24","create:large_cogwheel 8","create:shaft 64","create:creative_motor 8","create:creative_fluid_tank 4","amine_solution_bucket 4","ethylene_glycol_bucket 4","steam_bucket 2","natural_gas_bucket","create:fluid_tank 64","create:goggles","create:wrench","minecraft:scaffolding 64","pipe_label 8"])

# ---- 15 train
x=pad(15,"Freight with a real train (Ports & Freight)",["The track runs 260 blocks east behind the station.","1. An Air Dock here beside the track, another at the","   far end (sign over there).","2. Build a train with a vault, by the track here.","3. Dock here, Contracts: accept one that goes to the","   other dock. Load my ship puts the crates on the train.","4. Drive there, stand still: does it pay?","5. Next: a loading arm that fills a tank wagon.","","-Nobody has tried this with a real train yet."],w=330)
chest(x+18,-6,["portsfreight:air_dock 2","portsfreight:boat_dock 2","create:track_station 2","create:track 64","create:railway_casing 16","create:item_vault 9","create:fluid_tank 9","create:controls 2","create:super_glue","create:brass_casing 32","create:creative_crate","minecraft:emerald 64","loading_arm 2","create:cogwheel 8","create:creative_motor 2","create:creative_fluid_tank 2","minecraft:red_bed"])
C3=[]  # the train track that used to run through station 16 to 19 is gone

# ---- 16 everything
x=pad(16,"Everything at once",["Walk round it, press F3 and look at the frame rate.","1. Is anything ugly, too dark, or not like Create?","2. Mods > this mod > Config > My graphics > Detail:","   try Low Detail. Can you see the difference?","3. Try it with your shaders.","4. Fly up: do the far towers look right?"],wide=62)
for i,(n,r,dx) in enumerate(((3,20,4),(4,26,12),(5,38,22))): tw(f"@unit tower {n} {x+dx} -60 -28 {r} 3 5 4 head")
tw(f"@unit QUENCH 8 {x+32} -60 -28 south"); tw(f"@unit FURNACE 3 {x+42} -60 -24 south"); tw(f"@unit COOLING 3 {x+4} -60 -14 south"); tw(f"@unit TRAIN 2 {x+19} -60 -14 south"); tw(f"@unit LNGTANK 2 {x+56} -60 -20 south"); tw(f"@unit COLDBOX 1 {x+34} -60 -14 south"); tw(f"@unit EXCHANGER 1 {x+41} -60 -14 south"); tw(f"@unit SEPARATOR 1 {x+48} -60 -8 south"); tw(f"@unit ELECTROLYZER 1 {x+54} -60 -8 south")
tw(f"pump {x+32} -60 -7 STANDARD south"); tw(f"pump {x+38} -60 -8 LARGE south"); tw(f"@w motor LARGE {x+26} -59 -7 south 128")
chest(x+14,-5,["create:goggles","create:wrench"])
MAIN=C
x=at(15)
open("start.txt","w").write("\n".join(START+forced("add"))+"\n"); open("main.txt","w").write("\n".join(MAIN)+"\n"); open("late.txt","w").write("\n".join(LATE)+"\n")
x11=at(11); C=[]
far=[f"forceload add {x11} 140 {x11+31} 175",f"forceload add {x} -47 {x+270} -16"]
END=list(C2)+C3
C.clear(); sign(x11+16,152,["Back to","the start of","the line"],go(11),rot=8,wood="dark_oak"); sign(x+258,-24,["Back to","station 15"],go(15),wood="dark_oak"); sign(x+10,-5,["Far end of","the track"],f"/tp @s {x+256} -60 -22 180 0",wood="dark_oak"); sign(x11+10,-5,["To the end of","the line"],f"/tp @s {x11+18} -60 150 0 0",wood="dark_oak")
c(f"fill {x+240} -61 -32 {x+264} -61 -18 minecraft:smooth_stone")
open("far.txt","w").write("\n".join(far)+"\n"); open("far2.txt","w").write("\n".join(END+C)+"\n")
print(len(MAIN),"commands")
