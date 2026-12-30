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
