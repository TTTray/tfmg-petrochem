"""Numbered signs, markers and starter pipes for the test world. guide.py [full] > g.txt; full: every pipe is laid, to prove that the way works."""
import sys,json
FULL="full" in sys.argv
src=open("world.py").read().split("# ---- 0 start")[0]; exec(src); C.clear()
SX=lambda n: {17:684,18:728,19:800}.get(n) or at(n)
go=lambda n:f"/tp @s {SX(n)+8.5} -60 5.5 180 5"
def px(t,bold=False): return sum({**dict.fromkeys("i.:;,!|'",2),"l":3,**dict.fromkeys("It []",4),**dict.fromkeys('fk<>(){}*"',5),"@":7,"~":7}.get(q,6)+bold for q in t)
def wrap(t,most):
    l=[]
    for part in t.split("|"):
        cur=""
        for w in part.split():
            n=(cur+" "+w).strip()
            if px(n)>88: l.append(cur); cur=w
            else: cur=n
        l.append(cur)
    if len(l)>most or any(px(q)>90 for q in l): BAD.append(l)
    return l[:most]
SIGNS=[]; BAD=[]
def post(x,z,head,text,color,rot=0,y=Y,cmds=(),wood="oak"):
    l=[json.dumps({"text":head,"bold":True,"color":color})]+[json.dumps({"text":q,"color":"white"}) for q in wrap(text,3)]; l+=['""']*(4-len(l))
    for i,q in enumerate(cmds): d=json.loads(l[i]) if l[i]!='""' else {"text":""}; d["clickEvent"]={"action":"run_command","value":q}; l[i]=json.dumps(d)
    t=",".join("'"+a.replace("\\","\\\\").replace("'","\\'")+"'" for a in l)
    sb(x,y,z,f'minecraft:{wood}_sign[rotation={rot}]{{is_waxed:1b,front_text:{{messages:[{t}],has_glowing_text:1b,color:"white"}}}}'); SIGNS.append((x,y,z))
def number(x,y,z,t,color="yellow",size=2.2,far=0.45):
    c(f"summon minecraft:text_display {x} {y} {z} {{text:'{json.dumps({'text':str(t),'color':color,'bold':True})}',billboard:\"center\",see_through:0b,background:0,shadow:1b,brightness:{{sky:15,block:15}},view_range:{far}f,Tags:[\"petrotest\",\"petro2\",\"guide\"],transformation:{{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[{size}f,{size}f,{size}f]}}}}")
def step(n,x,z,text,rot=0,y=Y,at=None):
    """A sign that says what to do; its number floats over it, or over the place where it is done."""
    post(x,z,f"STEP {n}",text,"yellow",rot,y); a=at or (x,y+1.3,z); number(a[0]+0.5,a[1]+0.8,a[2]+0.5,n,size=1.1) # small and high: up close a big one hides what is to be clicked
def note(x,z,head,text,rot=0,y=Y): post(x,z,head,text,"aqua",rot,y)
HERE,HIT="minecraft:lime_concrete","minecraft:yellow_concrete"
def mark(kind,x0,z0,x1=None,z1=None): c(f"fill {x0} -61 {z0} {x1 if x1 is not None else x0} -61 {z1 if z1 is not None else z0} {kind}")
def lay(kind,a,b,d): tw(f"@unit {kind} 0 {a[0]} {a[1]} {a[2]} {d}")
def line(*pts):
    """All blocks from corner to corner, each with the way it came."""
    r=[(pts[0],None)]
    for a,b in zip(pts,pts[1:]):
        d=[(q>p)-(q<p) for p,q in zip(a,b)]; assert sum(map(abs,d))==1,(a,b); p=a
        name={(1,0,0):"east",(-1,0,0):"west",(0,0,1):"south",(0,0,-1):"north",(0,1,0):"up",(0,-1,0):"down"}[tuple(d)]
        while p!=b: p=tuple(i+j for i,j in zip(p,d)); r.append((p,name))
    r[0]=(r[0][0],r[1][1]) if len(r)>1 else (r[0][0],"east"); return r
def leg(kind,color,*pts,first=1,last=1,skip=()):
    """A pipe to be laid by hand: its first and last blocks are there, the floor shows the way."""
    l=line(*pts)
    for i,(p,d) in enumerate(l):
        mark(f"minecraft:{color}_concrete",p[0],p[2])
        if p in skip: continue
        if FULL or i<first or i>=len(l)-last: lay(kind,p,None,d)
def pump(x,y,z,d,cog=None,mo=None,face=None,rpm=256):
    """Creative ones: nothing else is needed where pumping is not what is tried out."""
    for q in (cog,mo):
        if q: sb(*q,"air")
    sb(x,y,z,P+f"creative_pump[facing={d}]")
def box(x,z,*items): sb(x,Y,z,"air"); chest(x,z,list(items))
def goodbad(n):
    x=SX(n)+10; k=(n-1)%8; h=(n-1)//8; lamp=(9+k*2,-58-h,-7)
    def cmd(col,word,colr): return [f"/setblock {lamp[0]} {lamp[1]} {lamp[2]} minecraft:{col}_concrete",f"/tellraw @a {{\"text\":\"[TEST] station {n}: {word}\",\"color\":\"{colr}\"}}"]
    post(x,-2,"IT WORKS","click me when|all steps are ok","green",cmds=cmd("lime","GOOD","green")+[""][:0],wood="warped")
    post(x+1,-2,"SOMETHING|"[:9],"is wrong: click, then type it in chat","red",cmds=cmd("red","BAD: type in chat what went wrong, Claude reads it later","red"),wood="crimson")
def wipe(a,b,y=-12,z0=-33,z1=-5):
    for q in range(a,b+1,16):
        for h in range(-60,y,24): c(f"fill {q} {h} {z0} {min(q+15,b)} {min(h+23,y)} {z1} air")
    c(f"fill {a} -61 -32 {b} -61 -4 minecraft:smooth_stone")
def text(n,title,lines): board(SX(n)+(4.5 if n else 0.5),-4.2,f"{n}. {title}" if n else title,lines,w=600,y=Y+1.5)

c("forceload add 400 32 430 175","forceload add -40 -64 215 47","forceload add 216 -64 471 47","forceload add 472 -64 760 47","forceload add 761 -64 870 47","kill @e[type=minecraft:text_display]")

# ---- boards
LEGEND=["LIME floor: put something down here","YELLOW floor: click here","Colored line on the floor: a pipe goes along here"]
T={0:("TFMG: Petrochemical Works 0.8.61, test world",["Click a sign on the wall to go to a station.","At each one just follow the numbers: STEP 1, STEP 2 ...",""]+LEGEND+["","Done? Click IT WORKS or SOMETHING IS WRONG in front of it.","The wall here turns green or red. What you type in chat","is kept, Claude can read it afterwards."]),
1:("Build a distillation tower",["Follow the numbers on the lime square.","The finished one behind shows what it should look like."]),
2:("Open the door of a running tower",["Stand in front of the door and follow the numbers."]),
3:("Pipe a tower",["LEFT is yours, RIGHT is a finished one to copy.","Follow the colored lines on the floor. The first and","the last piece of every pipe are there already."]),
4:("Build machines from their parts",["Every sign stands at a lime spot and lists the parts.","Hold a part: green outlines show where it goes.","Finished ones stand behind."]),
5:("A machine that builds itself",["Flip three levers and watch. Nothing else to do."]),
6:("Craft a foundation",["The crafters stand ready and hold the first recipe."]),
7:("Control room (DCS)",["A little plant stands at the back: tank, pump, valve,","tank, flare. You link it to a computer."]),
8:("Power Grid wires",["Source, breaker, battery and three motors.","The first two pairs of wires hang already."]),
9:("Measuring and valves",["Four small set-ups, one number each."]),
10:("Flares",["Two flares are burning. Play with them."]),
11:("Lay a pipeline",["From this full tank to the empty one 150 blocks behind","you. Follow the yellow line over the road."]),
12:("Drill a well",["Up the ladder, the rest is up there."]),
13:("Frack a well",["LEFT: a well in shale with a finished skid beside it.","RIGHT: the same well, never fracked.","Flip one lever and watch, the rest runs by itself."]),
14:("Gas plant",["Raw gas in on the left, natural gas out on the right.","You lay four pipes along the colored lines.","Pumps, motors, steam and the leftovers are done."]),
15:("Big pipes and big pumps",["BACK: a finished line that is running.","FRONT: build the same."]),
16:("Everything at once",["A look around: speed and looks."]),
18:("Cracking plant",["LEFT: it runs, from naphtha to ethylene. Look around.","RIGHT: build the furnace yourself, the pumps wait."]),
19:("Leaks and fires",["Tanks and a tower to shoot at, and what puts it out.","Go LEFT to RIGHT, the gasoline tank comes last."]),
17:("Plant power",["Generator > duct 13,800 V > switchgear > transformer >","tray 480 V > motor cabinets > motors.","On the right poles and 69,000 V over the road."])}
for n,(t,l) in T.items(): text(n,t,l)
for n in range(1,20): goodbad(n)
# lamps on the wall start grey
for n in range(1,20): sb(9+(n-1)%8*2,-58-(n-1)//8,-7,"minecraft:light_gray_concrete")
for n,t in ((18,["18","Cracking","plant"]),(19,["19","Fire","station"])): sign(8+(n-1)%8*2,-6,t,go(n),y=Y,wood="dark_oak",wall="south")

post(8,9,"TURN AROUND","The wall with all stations is behind you","aqua",8); number(8.5,-58.4,9.5,"TURN AROUND","aqua",1.6)
def piped(tx,tz,own=()):
    """A finished 4 x 4 tower of 14 rings with six outputs: crude and water come in at the north, products and warm water go away."""
    ctank(tx+1,-59,tz-2,"tfmg:crude_oil"); pump(tx+1,-59,tz-1,"south"); ctank(tx-2,-58,tz+2,"minecraft:water"); pump(tx-1,-58,tz+2,"east")
    for y in (-59,-58,-55,-52,-49,-46):
        if y not in own: pump(tx+4,y,tz+2,"east"); sb(tx+5,y,tz+2,"create:creative_fluid_tank")
    pump(tx+2,-44,tz+2,"up"); sb(tx+2,-43,tz+2,"create:creative_fluid_tank"); motor(tx,-60,tz-1,"south",256)
# ---- 1
x=36
mark(HIT,x+13,-10); mark(HERE,x+12,-15)
step(1,x+10,-9,"16 Tower Bases on the lime square")
step(2,x+12,-8,"Hold Shells: click the base, one ring closes")
step(3,x+14,-8,"Click the rim on top: each click a ring, 14 in all")
step(4,x+16,-9,"Door: 2 Hatches here, one on the other",at=(x+13,-59.6,-10))
step(5,x+18,-11,"Go in. 4 Trays: click wall, 3 blocks apart",rot=0)
step(6,x+18,-13,"Tower Head on top. Bolt the door: wrench",rot=0)
step(8,x+20,-15,"Hold an Output: 6 green boxes. Fill them all",rot=0,at=(x+16,-55,-13))
tw(f"@unit tower 4 {x+22} -60 -24 14 3 5 6 head tfmg:crude_oil")
tw(f"runtower {x+22} -60 -24 tfmg:crude_oil minecraft:water")
for h in (1,2): sb(x+23,Y+h,-21,P+"tower_hatch")
tw(f"@unit door BOLTED {x+23} -59 -21")
c(f"fill {x+16} -60 -6 {x+20} -60 -6 air"); box(x+18,-6,"create:wrench","create:goggles","tower_base 20","tower_shell 200","tower_hatch 4","tower_tray 28","tower_head 4","tower_outlet 8","create:creative_motor 2","minecraft:scaffolding 64")
step(7,x+10,-18,"Motor on the lime spot, shaft to the tower: 256",at=(x+12,-59,-15))
c(f"fill {x+10} -60 -11 {x+10} -47 -11 minecraft:white_concrete"); sb(x+10,-46,-11,"minecraft:lime_concrete"); number(x+10.5,-44.6,-10.5,"WALL UP TO HERE","green",1.2)
ctank(x+13,-58,-16,"tfmg:crude_oil"); ctank(x+14,-57,-16,"minecraft:water"); pump(x+14,-58,-15,"north"); sb(x+14,-58,-16,"create:creative_fluid_tank")
post(x+16,-17,"STEP 9","CLICK ME: Crude Oil and Water start","yellow",0,cmds=[f"/setblock {x+13} -58 -15 tfmgpetro:creative_pump[facing=south]",f"/setblock {x+14} -57 -15 tfmgpetro:creative_pump[facing=south]"]); number(x+16.5,-58.4,-16.5,9)
note(x+22,-9,"DONE WHEN","goggles say: Runs, 40 mB per tick")
# ---- 2
x=72
c(f"fill {x+10} -60 -24 {x+26} -40 -13 air"); burners(x+16,-18); tw(f"@unit tower 4 {x+16} -60 -18 14 3 5 6 head tfmg:crude_oil")
for h in (1,2): sb(x+17,Y+h,-15,P+"tower_hatch")
tw(f"@unit door BOLTED {x+17} -59 -15"); piped(x+16,-18)
mark(HIT,x+17,-14)
step(1,x+13,-12,"Goggles on. Does the tower say it runs?")
step(2,x+15,-12,"Wrench: click the bar on the door")
step(3,x+17,-11,"Empty hand: open it. All pours out")
step(4,x+19,-12,"Shut it within 8 seconds: rest stays in")
step(5,x+21,-12,"Wrench: bolt it. Then empty hand on the wall")
# ---- 3
x=108
piped(58,-24)
wipe(x,x+12); c(f"fill {x+13} -60 -30 {x+13} -52 -5 air",f"fill {x+16} -60 -26 {x+20} -44 -21 air",f"fill {x+21} -60 -26 {x+24} -43 -8 air",f"fill {x+13} -60 -20 {x+16} -52 -15 air",f"fill {x+17} -44 -20 {x+20} -43 -17 air"); mark("minecraft:smooth_stone",x+13,-32,x+13,-4)
def tower3(tx,done):
    global FULL
    was=FULL; FULL=FULL or done
    burners(tx,-20); tw(f"@unit tower 4 {tx} -60 -20 14 3 5 6 head")
    if not done: tw(f"tank {tx-2} -60 -31 tfmg:crude_oil 90")
    else: ctank(tx+1,-59,-27,"tfmg:crude_oil")
    # water comes in on the west side, well away from the crude line
    lay("steel",(tx-1,-58,-18),None,"west"); pump(tx-2,-58,-18,"east"); ctank(tx-3,-58,-18,"minecraft:water")
    P3=(tx+1,-59,-24); leg("steel","brown",(tx+1,-59,-26),(tx+1,-59,-21),skip=[P3])
    if FULL: pump(*P3,"south"); motor(tx,-60,-21,"south",256)
    for y in (-59,-58,-55,-52,-49,-46): pump(tx+4,y,-18,"east")
    if not done:
        for i in range(3): c(f"fill {tx+7} -60 {-27+i*6} {tx+9} -57 {-26+i*6} create:fluid_tank")
        f=FULL; FULL=True; leg("steel","black",(tx+5,-59,-18),(tx+5,-59,-20),(tx+6,-59,-20)); FULL=f
        leg("steel","orange",(tx+5,-58,-18),(tx+5,-58,-15),(tx+6,-58,-15))
        leg("steel","light_blue",(tx+5,-55,-18),(tx+5,-55,-26),(tx+5,-58,-26),(tx+6,-58,-26))
    else:
        for y in (-59,-58,-55): sb(tx+5,y,-18,"create:creative_fluid_tank")
    for y in (-52,-49,-46): sb(tx+5,y,-18,"create:creative_fluid_tank")
    pump(tx+2,-44,-18,"up"); sb(tx+2,-43,-18,"create:creative_fluid_tank"); FULL=was
tx=x+4; tower3(tx,False); tower3(x+17,True)
mark(HERE,tx+1,-24); mark(HERE,tx,-21)
step(1,x+3,-25,"Brown line: Big Steel Pipe, crude tank to tower",rot=4)
step(2,x+3,-23,"Creative Pump, arrow to the tower. No motor",rot=4,at=(tx+1,-57,-24))
step(3,x+3,-21,"Creative Motor here, set it to 256",rot=4,at=(tx,-59,-21))
step(4,x+9,-12,"Orange line, DIESEL: lay Big Steel Pipe")
step(5,x+11,-12,"Blue line, KEROSENE: lay Big Steel Pipe")
step(6,x+13,-12,"Goggles on: does it run, do the tanks fill?")
note(x+7,-12,"BLACK LINE","HEAVY OIL, done as an example")
note(x+15,-12,"READY MADE","the right one runs already")
box(x+14,-6,"create:wrench","create:goggles","steel_main 64","creative_pump 4","create:creative_motor 2","create:fluid_pipe 32","create:mechanical_pump 4","create:cogwheel 4","minecraft:red_dye 8","minecraft:blue_dye 8","minecraft:scaffolding 64")
c(f"fill {x+22} -60 -10 {x+28} -58 -8 air")
# ---- 4
x=144; mark("minecraft:smooth_stone",x,-11,x+30,-11)
def spot(n,px_,name,parts,last,*kit):
    mark(HERE,px_,-11); step(n,px_-1,-9,name,at=(px_,-59,-11)); post(px_+1,-9,"PARTS",parts,"aqua"); post(px_+3,-9,"THEN",last,"aqua"); box(px_+2,-9,*kit,"create:goggles","create:wrench","create:creative_motor")
c(f"fill {x+12} -60 -5 {x+18} -60 -5 air")
spot(1,x+5,"Put the Chiller Skid on the lime","all in this chest: hold one, green shows where","Motor in the wooden frame","chiller","drum 2","compressor","control_panel","tfmg:propane_bucket 4")
spot(2,x+14,"Put the Heat Exchanger on the lime","all in this chest: 2 Drums, then 2 Bundles","No motor. Done when goggles say so","heat_exchanger","drum 2","tube_bundle 2")
spot(3,x+23,"Put the Cooling Tower on the lime","all in this chest: Shell, Fan, Packing, Hatch","Hatch at the back. Go in and look up","cooling_tower","tower_shell 128","industrial_fan","packing 4","tower_hatch")
mark(HERE,x+15,-27); step(4,x+13,-26,"Big Cabin Furnace on the lime behind it",at=(x+15,-59,-27))
post(x+17,-26,"PARTS","all in this chest: Shell, Burners, Bundles, Hatch","aqua"); box(x+19,-26,"big_cabin_furnace","tower_shell 192","burner 5","tube_bundle 5","tower_hatch","create:goggles","create:wrench","create:creative_motor","minecraft:scaffolding 64")
step(5,x+29,-9,"Hold a Shaft: green shows where motors go")
# ---- 5
x=180
for hx,it in ((x+10,["drum 2","compressor","control_panel"]),(x+18,["tower_shell 128","industrial_fan","packing 8"])): sb(hx,-59,-13,"air"); sb(hx,-60,-13,"minecraft:hopper[facing=north,enabled=false]"); chest(hx,-13,it,y=-59)
step(1,x+12,-11,"Lever: watch the chiller build itself")
step(2,x+20,-11,"Lever: a cooling tower. SLOW: one part a second")
x0=x+26; tw(f"@unit site 0 {x0} -60 -20 south 0 0 CHILLER")
sb(x0,-60,-18,"create:deployer[facing=north,axis_along_first=true]"); sb(x0-1,-60,-18,"create:shaft[axis=x]"); motor(x0+1,-60,-18,"west",128)
sb(x0-2,-60,-18,"air"); sb(x0-1,-60,-18,"air"); 0 and sb(x0-2,-60,-18,'create:deployer[facing=north,axis_along_first=true]{Mode:"USE",Inventory:[{Slot:0b,id:"tfmgpetro:tower_hatch",count:2}],HeldItem:{id:"tfmgpetro:tower_hatch",count:2}}')
sb(x0+1,-59,-18,"minecraft:polished_andesite"); sb(x0+1,-59,-17,"minecraft:lever[face=wall,facing=south,powered=true]"); sb(x0,-59,-18,"minecraft:hopper[facing=down,enabled=false]"); chest(x0,-18,["drum 2","compressor","control_panel"],y=-58)
step(3,x0,-16,"Lever: the same with a Create Deployer")
# ---- 6
x=216; z=-16; c(f"fill {x+9} -60 -18 {x+22} -53 -14 air")
c(f"fill {x+10} -60 {z} {x+16} -60 {z} minecraft:polished_andesite")
W,H=7,5; K={"F":"create:fluid_pipe","P":"tfmg:heavy_plate","C":"create:shaft","T":"tfmg:steel_truss"}
G=["       ","       "," FPPPF "," PPCPP "," TTTTT "]
for j in range(H):
    for i in range(W):
        q=G[j][i]; y=-59+H-1-j; pt="right" if j==H-1 else "down"
        sb(x+10+i,y,z,f"create:mechanical_crafter[facing=south,pointing={pt}]"+("" if q==" " else f"{{Inventory:{{Size:1,Items:[{{Slot:0,id:\"{K[q]}\",count:1}}]}}}}"))
sb(x+17,-59,z,"minecraft:barrel[facing=up]"); sb(x+17,-60,z,"minecraft:polished_andesite"); sb(x+9,-59,z,"create:cogwheel[axis=z]"); motor(x+9,-59,z-1,"south",64)
sb(x+13,-60,z+1,"minecraft:stone_button[face=wall,facing=south]")
step(1,x+12,-13,"Press the button: a Chiller Skid is made")
step(2,x+17,-13,"It falls into this barrel")
step(3,x+19,-13,"Now you: copy Heat Exchanger from JEI")
step(4,x+21,-13,"Button again. Fun or a chore?")
# ---- 7
x=252
mark(HERE,x+7,-13); step(1,x+6,-11,"Put the Control Computer on the lime",at=(x+7,-59,-13))
step(2,x+9,-24,"Tank Transmitter on the side of this tank",rot=4)
step(3,x+18,-24,"Tank Transmitter on the side of this one",rot=12)
step(4,x+9,-11,"Click it. START: click the 1st line")
step(5,x+11,-11,"Linked 5 or 6? See page PLANT")
step(6,x+13,-11,"Click a tank, Make a rule, click the motor")
step(7,x+15,-11,"Set numbers. Add rule and run")
step(8,x+17,-18,"Does the pump do what your rule says?",at=(x+13,-59,-22))
box(x+14,-6,"control_computer","tank_level_gauge 4","control_desk 3","lcd_panel 15","control_tablet","control_box 2","flow_meter 2","alarm_lamp 4","siren","light_post 2","create:goggles","create:wrench","breaker_panel")
exec(open("guide07.py").read())
# ---- 8
x=288
def wire(a,i,b,j,col): tw(f"@w wire insulated_copper_wire {a[0]} {a[1]} {a[2]} {i} {b[0]} {b[1]} {b[2]} {j} {col}")
for i,col in enumerate(("red","blue")): wire((x+8,-60,-14),i,(x+12,-60,-14),i,col); wire((x+12,-60,-14),i+2,(x+17,-60,-14),i,col)
step(1,x+8,-11,"Look: these wires hang already. Goggles on")
step(2,x+12,-11,"Breaker off: small motor stops. On again!")
step(3,x+17,-11,"Hold wire: red here to red on the next motor")
step(4,x+19,-11,"The same blue to blue. Does it turn?")
step(5,x+15,-16,"Wire the battery cabinet too")
step(6,x+26,-11,"Then the LARGE motor. Trips the breaker?")
step(7,x+28,-11,"Hold right click under its screen: 100 A. Again")
# ---- 9
x=324
def endless(px,fl): c(f"fill {px} -60 -19 {px+2} -58 -16 air"); ctank(px+2,-60,-17,fl); pump(px+3,-60,-17,"east",(px+3,-60,-16)); c(f"fill {px+5} -60 -19 {px+7} -58 -17 air",f"fill {px+5} -60 -19 {px+7} -58 -17 create:fluid_tank")
endless(x+7,"tfmg:diesel"); endless(x+16,"tfmgpetro:jet_fuel"); sb(x+11,-60,-17,P+"metering_valve[facing=east]"); sb(x+20,-60,-17,P+"control_valve[facing=east]")
# the manifold: one pump, three tanks to fill, slowly enough to watch
c(f"fill {x+25} -60 -21 {x+29} -57 -16 air"); ctank(x+27,-60,-20,"tfmg:gasoline"); sb(x+27,-60,-19,"create:mechanical_pump[facing=south]"); sb(x+26,-60,-19,"create:cogwheel[axis=z]"); motor(x+26,-60,-20,"south",64); sb(x+27,-60,-18,P+"manifold[north=true]")
for dx,dz in ((-1,-18),(1,-18),(0,-17)): c(f"fill {x+27+dx} -60 {dz} {x+27+dx} -57 {dz} create:fluid_tank")
step(1,x+10,-14,"Metering Valve: set buckets, press button")
step(2,x+19,-14,"Click the meter on top, set 20: it shuts itself")
step(3,x+16,-23,"Small pump: click it, press Run one now")
step(4,x+25,-14,"MANIFOLD shares one pump out over three tanks")
step(5,x+27,-14,"Stand behind it, click a side: set its share")
step(6,x+29,-14,"Set one to 0: that tank stops filling")
# they are full long before anybody gets here
post(x+21,-14,"CLICK ME","empties this tank, so that it flows again","aqua",cmds=[f"/fill {x+21} -60 -19 {x+23} -58 -17 minecraft:air",f"/fill {x+21} -60 -19 {x+23} -58 -17 create:fluid_tank"])
post(x+31,-14,"CLICK ME","empties the three tanks|of the manifold","aqua",cmds=[f"/fill {x+26} -60 -18 {x+28} -57 -17 minecraft:air replace create:fluid_tank"]+[f"/fill {x+27+dx} -60 {dz} {x+27+dx} -57 {dz} create:fluid_tank" for dx,dz in ((-1,-18),(1,-18),(0,-17))])
# ---- 10
x=360
sb(x+22,-60,-17,"create:analog_lever[face=floor,facing=north]")
step(1,x+13,-15,"Empty hand on the flare foot: settings")
step(2,x+11,-15,"Lever at the foot: big flare off and on")
step(3,x+22,-14,"Turn this lever slowly: flame gets lower")
step(4,x+24,-14,"Dye the pipe. Sneak + dye: one piece")
step(5,x+19,-8,"Click NIGHT below. Low flames in its window")
# ---- 11
x=396; X=x+16
mark(HIT,X,-9,X,155); mark(HERE,X-1,22,X+1,24)
mark(HIT,X,-9)
mark(HERE,X,-9); step(1,x+12,-6,"Creative Pump on the tank, arrow away from it",at=(X,-58,-9))
step(2,x+18,-6,"Pipeline Terminal right in front of the pump",at=(X,-58,-8))
c(f"fill {x+20} -60 -6 {x+21} -60 -6 air"); step(3,x+20,-6,"Sneak + click it with Pipeline. Lay to step 4")
box(x+22,-6,"creative_pump 2","create:wrench","create:goggles","pipeline 320","pipeline_terminal 4","big_pump 2","pipeline_tap 2","pipe_bridge 8","create:metal_girder 64","create:creative_motor 3","flow_meter 2","minecraft:yellow_dye 8")
step(4,X-3,21,"Big pump: click end of the line with it",rot=8,at=(X,-58,23))
step(5,X+3,21,"Motor on its side, set 256. Lay on to the end",rot=8)
sb(X,-60,152,"air"); sign(X-5,152,["Back to","the start of","the line"],go(11),rot=8,wood="dark_oak")
sb(X,-60,155,P+"pipeline_terminal[facing=north]")
step(6,X-3,150,"The line joins this terminal by itself",rot=8,at=(X,-57,155))
step(7,X+3,150,"Goggles on the tank: does oil come?",rot=8)
# ---- 12
x=432
step(1,x+21,-14,"Up this ladder",rot=12)
step(2,x+18,-13,"LOWER lever: it drills 10 blocks",y=-46,rot=12,at=(x+16,-44.9,-15))
step(3,x+18,-16,"UPPER lever: the piston goes back up",y=-46,rot=12)
step(4,x+18,-18,"Click string with Stems, 10. Upper lever back",y=-46,rot=12)
step(5,x+16,-18,"Through? Click string with the Wellhead",y=-46,rot=8)
sb(x+14,-44,-13,P+"creative_pump[facing=down]"); ctank(x+14,-43,-13,"tfmgpetro:drilling_mud")
note(x+15,-10,"WATCH HERE","the string goes down behind glass")
exec(open("guide13.py").read())
# ---- 14
x=504; wipe(x,x+30,y=-32); c(f"fill {x+31} -61 -32 {x+35} -61 -5 minecraft:grass_block")
def sink(px_,py,pz,d): # a pump and an endless tank take what is left over
    v={"east":(1,0),"west":(-1,0),"north":(0,-1),"south":(0,1)}[d]; s=(0,1) if v[0] else (-1,0)
    q=(px_+v[0],py,pz+v[1]); sb(*q,"create:creative_fluid_tank"); b={"east":"west","west":"east","north":"south","south":"north"}[d]
    pump(px_,py,pz,d,(px_+s[0],py,pz+s[1]),(q[0]+s[0],py,q[2]+s[1]),b)
tw(f"@unit SEPARATOR 1 {x+5} -60 -18 south")
ctank(x+1,-60,-10,"tfmgpetro:raw_gas"); pump(x+1,-60,-11,"north",(x+2,-60,-11),(x+2,-60,-10),"north")
leg("steel","yellow",(x+1,-60,-12),(x+1,-60,-19),(x+1,-59,-19),(x+2,-59,-19))
sink(x+8,-59,-19,"east"); sink(x+6,-60,-21,"north")
def gas(kind,gx,fill_):
    tw(f"gastower {kind} {gx} -60 -21"); motor(gx,-60,-22,"south",256)
    ctank(gx+1,-58,-23,"tfmgpetro:steam"); sb(gx+1,-58,-22,"create:mechanical_pump[facing=south]"); sb(gx+2,-58,-22,"create:cogwheel[axis=z]"); motor(gx+2,-58,-23,"south",64)
gas("AMINE",x+12,0); gas("GLYCOL",x+20,0)
exec(open("guide14.py").read())
# ---- 15
x=540; z=-14
leg("steel","orange",(x+7,-60,z),(x+12,-60,z),first=2); leg("steel","orange",(x+18,-60,z),(x+26,-60,z),first=0,last=2)
mark(HERE,x+13,z-1,x+17,z+1); mark(HIT,x+15,z)
if FULL: tw(f"pump {x+15} -60 {z} LARGE east"); motor(x+15,-59,z+3,"north",256)
step(1,x+15,z+5,"Look east: Large Pump on yellow block",at=(x+15,-58,z))
step(2,x+17,z+5,"Creative Motor on its side, set it to 256")
step(3,x+9,z+3,"Orange line: Big Steel Pipe up to the pump")
step(4,x+22,z+3,"Orange line: from the pump to the tank")
step(5,x+20,z+3,"Empty hand on a pipe: how much flows?")
note(x+15,-21,"FINISHED","this one behind runs already")
# ---- 16
exec(open("guide16.py").read())
x=576
step(1,x+10,-4,"Walk around. Press F3: your fps?")
step(2,x+15,-4,"Look at the names over the flanges. Clear?")
step(3,x+52,-16,"Furnace: motor in front turns the fans")
step(4,x+20,-4,"Anything ugly or not like Create?")
# ---- 17
x=684
step(1,x+4,-22,"Goggles on: look at the generator",rot=4)
step(2,x+11,-11,"Click a cabinet: only its motor stops")
step(3,x+13,-11,"Hold right click on the amps: 1. Trips! Click: reset")
mark("minecraft:light_blue_concrete",x+7,-18,x+7,-10); mark(HERE,x+7,-9); mark(HERE,x+22,-9)
tw(f"duct {x+7} -58 -19 {x+7} -56 -19 {x+7} -56 -17"); tw(f"duct {x+7} -60 -10 {x+7} -58 -10")
step(4,x+5,-15,"Power Duct: join these two along the blue line",at=(x+7,-54.6,-17))
step(5,x+6,-8,"High Voltage Pole on the lime",at=(x+7,-59,-9))
step(6,x+21,-8,"2nd pole. With cable on you it hangs itself",at=(x+22,-59,-9))
step(7,x+23,-8,"Pole Lamp on it. Does it light up?")
note(x+25,-8,"BY HAND","Power Line Cable: click pole, click next pole")
step(8,x+27,-8,"3rd pole round a corner: string it by hand")
sb(x+17,-60,-13,P+"cable_tray") if False else None

exec(open("guide18.py").read())

if BAD: print("TOO LONG:",*BAD,sep="\n",file=sys.stderr)
for q in SIGNS: c(f"execute unless block {q[0]} {q[1]} {q[2]} #minecraft:signs run say MISSING SIGN {q[0]} {q[1]} {q[2]}")
assert len(set(SIGNS))==len(SIGNS)
print("\n".join(C))
