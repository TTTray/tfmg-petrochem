"""0.8.67: a test world of its own for Trey's second round, only what he asked to have looked at again. round2.py > r2.txt, run on an empty flat world by fixworld.sh.
Light on purpose: plain signs without glow and hardly any floating text; 200 glowing signs took a third of the frame time in the old world."""
import io,contextlib,sys,json
with contextlib.redirect_stdout(io.StringIO()): exec(open("guide.py").read().split("c(\"forceload add")[0])
C.clear(); SIGNS.clear()
W=48; SX=lambda n:(n-1)*W; go=lambda n:f"/tp @s {SX(n)+8.5} -60 5.5 180 5" if n else "/tp @s 8.5 -60 25.5 180 0"
def _sign(x,y,z,l,kind):
    t=",".join("'"+a.replace("\\","\\\\").replace("'","\\'")+"'" for a in l); sb(x,y,z,f'minecraft:{kind}{{is_waxed:1b,front_text:{{messages:[{t}],color:"black"}}}}'); SIGNS.append((x,y,z))
def post(x,z,head,text,color="black",rot=0,y=Y,cmds=(),wood="birch"):
    l=[json.dumps({"text":head,"bold":True,"color":{"yellow":"dark_blue","aqua":"dark_green"}.get(color,color)})]+[json.dumps({"text":q}) for q in wrap(text,3)]; l+=['""']*(4-len(l))
    for i,q in enumerate(cmds): d=json.loads(l[i]) if l[i]!='""' else {"text":""}; d["clickEvent"]={"action":"run_command","value":q}; l[i]=json.dumps(d)
    _sign(x,y,z,l,f"{wood}_sign[rotation={rot}]")
def step(n,x,z,text,rot=0,y=Y,at=None): post(x,z,f"STEP {n}",text,"yellow",rot,y)
def sign(x,z,text,cmd,rot=0,y=Y,wood="birch",wall=None):
    t=[json.dumps({"text":a,"bold":True}) for a in text]+['""']*(4-len(text)); d=json.loads(t[0]); d["clickEvent"]={"action":"run_command","value":cmd}; t[0]=json.dumps(d)
    _sign(x,y,z,t,f"{wood}_wall_sign[facing={wall}]" if wall else f"{wood}_sign[rotation={rot}]")
NAMES=["Crude tower","Ethylene tower","Quench tower","Shoot a tank","Pipeline and pump","Big pipes","Motors on wires","Furnace and spill","Looks"]
def pad(n):
    x=SX(n); c(f"fill {x} -61 -36 {x+41} -61 -4 minecraft:smooth_stone",f"fill {x} -61 -3 {x+41} -61 -3 minecraft:yellow_concrete",f"fill {x} -61 -2 {x+47} -61 7 minecraft:gray_concrete",f"fill {x+42} -61 -36 {x+47} -61 -3 minecraft:grass_block")
    sign(x+4,-2,["Next","station"],go(n%len(NAMES)+1)); sign(x+5,-2,["Back to","the start"],go(0))
    k=n-1; lamp=f"{4+k} -58 16"
    def cmd(col,word,colr): return [f"/setblock {lamp} minecraft:{col}_concrete",f"/tellraw @a {{\"text\":\"[TEST] round 3, station {n}: {word}\",\"color\":\"{colr}\"}}"]
    post(x+7,-2,"IT WORKS","click me when all is ok","dark_green",cmds=cmd("lime","GOOD","green"),wood="warped"); post(x+8,-2,"NOT GOOD","click me, then type in chat","dark_red",cmds=cmd("red","BAD: type in chat what is wrong","red"),wood="crimson")
    board(x+4.5,-4.2,f"{n}. {NAMES[n-1]}",TXT[n],w=560,y=Y+1.5,scale=0.9); return x
TXT={1:["Build it from nothing. 4 x 4, 14 rings, 4 layers of trays.","The goggles tell you each next step. Is it clear?"],
2:["The tall one: 3 x 3, 44 rings, 14 layers of trays, 5 outputs.","Press U on a Tower Tray: JEI shows how it is built."],
3:["Spray Rings inside instead of trays make a Quench Tower.","3 x 3, 20 rings, 6 layers of Spray Rings, 3 outputs."],
4:["Shoot as many holes as you like: bow, guns, cannon.","Same spot again: the hole gets bigger."],
5:["Nothing moves without a turning pump. It may stand anywhere:","at the tank, or far out on the line. Terminal within 16 pipes."],
6:["New look: round, like a bigger pipeline.","Better now? Small and big pipe go together."],
7:["Hang the wires yourself. Red to red, blue to blue.","Nothing may trip as long as the volts fit."],
8:["Look at it from below and behind. Then open the door."],
9:["Is any of this still ugly? Take a picture with F2."]}
FL=f"forceload add 0 -48 {W*len(NAMES)-1} 47"
c("gamerule sendCommandFeedback false","gamerule doDaylightCycle false","gamerule doWeatherCycle false","gamerule doMobSpawning false","gamerule doTraderSpawning false","gamerule doPatrolSpawning false","gamerule keepInventory true","gamerule spawnRadius 0","time set 5000","weather clear","defaultgamemode creative","setworldspawn 8 -60 25 180",FL,"forceload add 192 48 239 95")
# ---- start: one wall
c("fill 0 -61 8 20 -61 30 minecraft:smooth_stone","fill 3 -60 16 13 -57 16 minecraft:light_gray_concrete")
board(8.5,17.08,"TFMG: Petrochemical Works 0.8.67, round 3",["Click a sign to go to a station. Lamps: green = good, red = not.","Something wrong? F2, then type it in chat. Claude reads both."],w=560,y=-56.6)
for i,q in enumerate(NAMES): sign(4+i,17,[str(i+1),*wrap(q,2)],go(i+1),y=-59,wall="south",wood="birch")
KIT=("create:wrench","create:goggles","minecraft:scaffolding 64","minecraft:ladder 32","create:creative_motor 2","creative_pump 8","create:creative_fluid_tank 8")
# ---- 1 to 3: towers from nothing. What they need waits at the back, taps beside it
def tower(n,size,rings,feeds,parts,steps):
    x=pad(n); a=x+16; mark(HERE,a,-24,a+size-1,-24+size-1)
    for i,f in enumerate(feeds): ctank(a+i+(size>3),-59+i,-26,f); pump(a+i+(size>3),-59+i,-25,"south")
    c(f"fill {a-3} -60 -21 {a-3} {-61+rings} -21 minecraft:white_concrete"); sb(a-3,-60+rings,-21,"minecraft:lime_concrete")
    for i,s in enumerate(steps): step(i+1,x+12+i*2,-14,s)
    box(x+14,-8,*parts,*KIT); return x
B=["Bases on two opposite corners of the lime","Shells: click base, then rim, up to green","Door: 2 Hatches, one on the other. Go in"]
E=["Head on top. Bolt the door: wrench","Hold an Output: green boxes. Fill them","Motor on the shaft, pumps on. Does it run?"]
x=tower(1,4,14,["tfmg:crude_oil","minecraft:water"],["tower_base 16","tower_shell 180","tower_hatch 2","tower_tray 16","tower_head","tower_outlet 6"],B+["4 layers of Trays, 3 blocks apart"]+E); burners(x+16,-24)
tower(2,3,44,["tfmgpetro:light_charge_gas","tfmgpetro:chilled_coolant"],["tower_base 9","tower_shell 360","tower_hatch 2","tower_tray 14","tower_head","tower_outlet 5"],B+["14 layers of Trays, 3 blocks apart"]+E)
tower(3,3,20,["tfmgpetro:hot_light_charge_gas","minecraft:water"],["tower_base 9","tower_shell 170","tower_hatch 2","spray_ring 6","tower_head","tower_outlet 3","pyrolysis_fuel_oil_bucket 4"],B+["6 layers of Spray Rings, 3 blocks apart","Click the wall with the oil buckets"]+E)
# ---- 4: tanks to shoot at
x=pad(4)
for i,(fl,n) in enumerate((("minecraft:water",90),("tfmg:crude_oil",90),("tfmg:diesel",90))):
    q=x+5+i*13; c(f"fill {q-2} -60 -27 {q+6} -60 -19 minecraft:stone_bricks",f"fill {q-1} -60 -26 {q+5} -60 -20 air"); tw(f"tank {q} -60 -25 {fl} {n}")
step(1,x+12,-13,"Shoot the water tank 20 times. 20 holes?"); step(2,x+14,-13,"Same hole again: does it grow?"); step(3,x+16,-13,"Heavy Plate on a hole. Closed?"); step(4,x+18,-13,"Crude: does the puddle look like oil?"); step(5,x+20,-13,"Diesel: light it. Is the fire steady?")
box(x+14,-8,"minecraft:bow","minecraft:arrow 64","minecraft:flint_and_steel","tfmg:heavy_plate 64","create:goggles","create:wrench","fire_extinguisher 2","minecraft:water_bucket 2")
c(f'item replace block {x+14} -60 -8 container.20 with minecraft:bow[enchantments={{levels:{{"minecraft:infinity":1}}}}]',f'item replace block {x+14} -60 -8 container.21 with minecraft:bow[enchantments={{levels:{{"minecraft:flame":1,"minecraft:infinity":1}}}}]')
# ---- 5: the pipeline, 80 blocks to the south
x=pad(5); X=x+16; tw(f"tank {X-2} -60 -26 tfmg:crude_oil 95"); 
for z in range(-21,-13): lay("steel",(X,-60,z),None,"south")
mark(HERE,X,-13); mark(HIT,X,-12,X,68); mark(HERE,X,28); mark(HERE,X,69); tw(f"tank {X-2} -60 70 tfmg:crude_oil 0")
step(1,X-3,-11,"Terminal on the lime, at the end of the pipe"); step(2,X+3,-11,"Sneak + click it with Pipeline. Follow yellow"); step(3,X+4,22,"Big pump on the end of the line",rot=8); step(4,X-4,34,"Motor on its side. Then lay on",rot=8); step(5,X-3,66,"Second terminal on the lime",rot=8); step(6,X+3,66,"Oil here? Take the motor off: does it stop?",rot=8); sign(X+5,66,["Back to","the start"],go(5),rot=8)
box(X+8,-8,"pipeline 320","pipeline_terminal 4","big_pump 2","pipeline_tap 2","create:creative_motor 3","create:mechanical_pump 4","create:fluid_pipe 32","tfmg:steel_pipe 32","create:wrench","create:goggles","minecraft:yellow_dye 8")
# ---- 6: big pipes
x=pad(6); ctank(x+6,-60,-28,"tfmg:diesel"); mark(HERE,x+6,-27); mark("minecraft:orange_concrete",x+6,-26,x+6,-16); c(f"fill {x+5} -60 -15 {x+7} -57 -13 create:fluid_tank")
ctank(x+14,-60,-28,"minecraft:water"); pump(x+14,-60,-27,"south"); 
for z in range(-26,-20): lay("steel",(x+14,-60,z),None,"south")
c(f"fill {x+11} -60 -20 {x+17} -60 -16 minecraft:stone_bricks",f"fill {x+12} -60 -19 {x+16} -60 -17 air",f"setblock {x+14} -60 -20 air")
for z in range(-28,-18):
    for k in (0,1): lay("steel",(x+24+k,-60,z),None,"south")
step(1,x+4,-13+1,"Orange: mix big, small pipe. Pump last, on lime"); step(2,x+14,-13,"This one is open: it runs out like a Create pipe"); step(3,x+16,-13,"Click pipes with an empty hand: no message?"); step(4,x+24,-13,"Side by side: they stay apart"); step(5,x+26,-13,"Wrench between them: joined, again: apart")
box(x+10,-8,"steel_main 64","water_main 64","create:fluid_pipe 64","tfmg:steel_pipe 64","creative_pump 4","create:creative_fluid_tank 4","create:fluid_tank 16","create:wrench","create:goggles","minecraft:red_dye 8")
# ---- 7: motors on wires by hand
x=pad(7); t=x+12; tw(f"@unit TRANSFORMER 1 {t} -60 -24 south"); sb(t,-60,-30,"powergrid:creative_voltage_source[facing=south]"); tw(f"@w volts 13800 {t} -60 -30")
for i,col in enumerate(("red","blue")): tw(f"@w wire insulated_copper_wire {t} -60 -30 {i} {t} -60 -24 {i} {col}")
for k,q in enumerate((x+8,x+14,x+20)): mark(HERE,q,-16)
step(1,x+8,-12,"Large Motors on the lime spots"); step(2,x+10,-12,"Wires: low front screws, 480 V, to the 1st motor"); step(3,x+12,-12,"It takes the volts by itself. Does it turn?"); step(4,x+14,-12,"Same wires on to 2nd and 3rd. Any trip?"); step(5,x+16,-12,"Leave it a minute. Volts steady?"); step(6,x+18,-12,"High Voltage Kit on one, top pair, 13.8 kV"); step(7,x+20,-12,"Volts display: nothing in front of it?")
box(x+14,-8,"large_motor 3","medium_motor 2","small_motor 2","powergrid:insulated_copper_wire 256","minecraft:red_dye 8","minecraft:blue_dye 8","create:wrench","create:goggles","create:shaft 16")
c(f"item replace block {x+14} -60 -8 container.24 with tfmgpetro:high_voltage_kit 2")
# ---- 8: a furnace at work
x=pad(8); f=x+12; tw(f"@unit FURNACE 3 {f} -60 -22 south")
for y,fl in ((-51,"tfmg:naphtha"),(-56,"minecraft:water")): pump(f-1,y,-23,"east"); ctank(f-2,y,-23,fl)
c(f"fill {f-2} -60 -23 {f-2} -57 -23 tfmg:steel_truss",f"fill {f-2} -55 -23 {f-2} -52 -23 tfmg:steel_truss"); pump(f+4,-60,-25,"south"); ctank(f+4,-60,-26,"tfmg:diesel"); pump(f+9,-56,-23,"east"); sb(f+10,-56,-23,"create:creative_fluid_tank"); pump(f+9,-58,-23,"east"); sb(f+10,-58,-23,"create:creative_fluid_tank"); tw(f"spin {f} -60 -22")
g=x+30; tw(f"@unit BIG_FURNACE 1 {g} -60 -22 south")
step(1,f,-13,"Fuel pipe: does it reach every burner?"); step(2,f+2,-13,"Blower: built in now, or still slapped on?"); step(3,f+4,-13,"More smoke? Type /petro smoke 5"); step(4,f+6,-13,"Open the door: naphtha, not water?"); step(5,g,-13,"Fly into the stack: solid?")
box(f+2,-8,"create:wrench","create:goggles","create:shaft 16","create:creative_motor 2")
# ---- 9: only to look at
x=pad(9); wx,wz=x+4,-22; sb(wx,-60,wz,P+"wellhead[facing=south]"); sb(wx+5,-60,wz,P+"frac_interface[facing=west]")
for i in (1,2,3): sb(wx+5+i,-60,wz,P+"frac_pump[facing=south]")
sb(wx+9,-60,wz,"create:basin"); sb(wx+9,-58,wz,"create:mechanical_mixer"); sb(wx+10,-58,wz,"create:cogwheel[axis=y]"); motor(wx+10,-57,wz,"down",128)
tw(f"@unit EXCHANGER 1 {x+22} -60 -22 south"); sb(x+30,-60,-20,P+"flare_base"); 
for i in range(1,6): sb(x+30,-60+i,-20,P+"flare_stack")
sb(x+30,-54,-20,P+"flare_cap") if 0 else None
pump(x+30,-60,-21,"south"); ctank(x+30,-60,-22,"tfmg:lpg"); pump(x+36,-60,-20,"south")
step(1,wx+7,-13,"Frac pumps, now with basin and mixer"); step(2,x+22,-13,"Heat Exchanger: legs and pipe ends"); step(3,x+30,-13,"Small flare"); step(4,x+36,-13,"Creative Pump: purple")
for q in (1,): post(9,24,"NEW","The old world is still there: start.sh old","aqua",rot=8)
if BAD: print("TOO LONG:",*BAD,sep="\n",file=sys.stderr)
for q in SIGNS: c(f"execute unless block {q[0]} {q[1]} {q[2]} #minecraft:signs run say MISSING SIGN {q[0]} {q[1]} {q[2]}")
c(f"forceload remove 0 -48 {W*len(NAMES)-1} 47","forceload remove 192 48 239 95")
print("\n".join(C))
