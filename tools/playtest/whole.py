#!/usr/bin/env python3
"""A whole plant, built, piped, powered, run and judged without anybody at the keyboard. Needs the test build (tw commands) in the pack server.
whole.py [name] [minutes]: crude through a pipeline with one pump out on the line > stabilizer > crude tower with its five products, and the gas to a tower of its own; ethane > four cabin furnaces in a row > exchanger > one quench tower > two trains of charge gas tower and C2 splitter > C3 splitter,
a boiler of Create: Massive Turbines > steam pipes > crude preheater and furnaces; steam of the exchanger > large tank > a turbine of Create: Massive Turbines > the second cooling tower,
cooling tower and chiller train in closed loops, one generator > transformer > wires > motors on every shaft. Pumps between machines are Creative Pumps, burners, the turbine and make-up water too."""
import heapq,os,re,shutil,subprocess,sys,time
DRY="dry" in sys.argv; NAME=sys.argv[1] if len(sys.argv)>1 else "whole1"; MIN=float(sys.argv[2]) if len(sys.argv)>2 else 20
H=os.path.expanduser; S=H("~/.cache/petro-packlive"); FLAT=H("~/.cache/petro-film/world-flat"); JAVA=H("~/.local/jdks/jdk-21.0.13.1+2/bin/java")
DIR={"north":(0,0,-1),"south":(0,0,1),"west":(-1,0,0),"east":(1,0,0),"up":(0,1,0),"down":(0,-1,0)}; BACK={"north":"south","south":"north","west":"east","east":"west","up":"down","down":"up"}
def go(p,d,n=1): v=DIR[d]; return (p[0]+v[0]*n,p[1]+v[1]*n,p[2]+v[2]*n)
def t(p): return "%d %d %d"%p
# ---------------------------------------------------------------- the server
class Server:
    def __init__(s,keep=False):
        w=f"{S}/{NAME}"
        if not keep:
            if os.path.exists(w): sys.exit(f"{w} is there already")
            shutil.copytree(FLAT,w)
        s.logf=f"{S}/run-{NAME}.log"; s.out=open(s.logf,"ab" if keep else "wb"); s.pos=os.path.getsize(s.logf) if keep else 0
        args=[JAVA]+open(f"{S}/user_jvm_args.txt").read().split()+["@"+subprocess.getoutput(f"ls {S}/libraries/net/neoforged/neoforge/*/unix_args.txt"),"nogui","--world",NAME]
        args=[a for a in args if not a.startswith("#")]
        import atexit; atexit.register(lambda: s.p.poll() is None and s.p.kill()); s.p=subprocess.Popen(["nice","-n","10"]+args,cwd=S,stdin=subprocess.PIPE,stdout=s.out,stderr=subprocess.STDOUT); s.wait(r"Done \(",120)
    def text(s): f=open(s.logf,errors="replace"); f.seek(s.pos); return f.read()
    def wait(s,what,secs):
        e=time.time()+secs
        while time.time()<e:
            x=s.text(); m=re.search(what,x)
            if m: return m
            if "Encountered an unexpected exception" in x: s.p.kill(); s.p.wait(); sys.exit("the server crashed, see "+s.logf)
            if s.p.poll() is not None: sys.exit("server is gone, see "+s.logf)
            time.sleep(.25)
        raise TimeoutError(what)
    n=0
    def do(s,lines,secs=60):
        """Sends them and gives back what the log said until all were done."""
        Server.n+=1; mark=f"mark-{Server.n}-end"; s.pos=os.path.getsize(s.logf)
        s.p.stdin.write(("\n".join(lines)+f"\nsay {mark}\n").encode()); s.p.stdin.flush(); s.wait(mark,secs); return s.text()
    def stop(s): s.do(["save-all flush"]); s.p.stdin.write(b"stop\n"); s.p.stdin.flush(); s.p.wait(60)
# ---------------------------------------------------------------- pipes find their own way
LO,HI=(-8,-60,-34),(222,22,112)
solid={}   # blocks of machines: cell -> owner
pipes={}   # cell -> net
def box(owner,a,b):
    for x in range(min(a[0],b[0]),max(a[0],b[0])+1):
        for y in range(min(a[1],b[1]),max(a[1],b[1])+1):
            for z in range(min(a[2],b[2]),max(a[2],b[2])+1): solid[x,y,z]=owner
near=[(0,0,0)]+list(DIR.values())
def bad(p,net,free):
    if not all(LO[i]<=p[i]<=HI[i] for i in range(3)) or p in solid or pipes.get(p,net)!=net: return True
    if p in free: return False
    for d in DIR.values():
        q=(p[0]+d[0],p[1]+d[1],p[2]+d[2])
        if q in solid or pipes.get(q,net)!=net: return True
    return False
RACK=(-15,-1); TRACKS=(-54,-51)
def step(q,k):
    if k not in("east","west") or not RACK[0]<=q[2]<=RACK[1]: return 1
    return .45 if q[2]%2==0 and q[1] in TRACKS else 3
def route(net,starts,goal,free):
    """From any of the cells to the goal; not beside machines or other pipes except at the ends."""
    h=lambda p:.45*abs(p[0]-goal[0])+abs(p[1]-goal[1])+abs(p[2]-goal[2]); todo=[(h(p),0,p,None) for p in starts]; heapq.heapify(todo); came={}; cost={p:0 for p in starts}; n=0
    while todo:
        f,g,p,d=heapq.heappop(todo)
        if p==goal: break
        if g>cost.get(p,1e9): continue
        n+=1
        if n>2500000: break
        for k,v in DIR.items():
            q=(p[0]+v[0],p[1]+v[1],p[2]+v[2])
            if q not in cost and bad(q,net,free): continue
            c=g+step(q,k)+(0.4 if d and d!=k else 0)+(0.02*(q[1]+60))
            if c<cost.get(q,1e9): cost[q]=c; came[q]=(p,k); heapq.heappush(todo,(c+h(q),c,q,k))
    if goal not in cost: raise SystemExit(f"no way for {net} to {goal} after {n}")
    way=[]; p=goal
    while p in came: way.append((p,came[p][1])); p=came[p][0]
    return way[::-1]
PIPES=[]
def net(name,sources,goals):
    """sources: (port cell, side) with a Creative Pump put on it, or (cell, side, None) for a pipe that starts there by itself. goals: (cell of machine, side)."""
    NETS.append((name,sources,goals))
    for s in sources:
        a=go(s[0],s[1],1 if len(s)==3 else 2)
        if len(s)==2: solid[go(s[0],s[1])]=name
        for c in (a,go(a,s[1]),go(a,s[1],2)): pipes.setdefault(c,name)
    for p,d in goals:
        for c in (go(p,d),go(p,d,2),go(p,d,3)): pipes.setdefault(c,name)
NETS=[]
def supports():
    """Pipe racks: frames under the tracks, and a post under every other pipe that runs high."""
    out=[]; taken=set(pipes)|set(solid); free=lambda p:p not in taken
    def put(p,what):
        if free(p): out.append(f"setblock {t(p)} {what}"); taken.add(p)
    rack=[p for p in pipes if RACK[0]<=p[2]<=RACK[1] and p[1] in TRACKS and p[2]%2==0 and ((p[0]+1,p[1],p[2]) in pipes or (p[0]-1,p[1],p[2]) in pipes)]
    if rack:
        xs=[p[0] for p in rack]; zs=[p[2] for p in rack]
        for x in range(min(xs)+2,max(xs),8):
            here=[p for p in rack if p[0]==x]
            if not here: continue
            z0,z1=min(p[2] for p in here)-1,max(p[2] for p in here)+1; top=max(p[1] for p in here)-1
            for z in (z0,z1):
                for y in range(-60,top+1): put((x,y,z),"tfmg:steel_truss[axis=y]")
            for y in TRACKS:
                if y-1<=top:
                    for z in range(z0+1,z1): put((x,y-1,z),"tfmg:steel_truss[axis=z]")
    n=0
    for p in sorted(pipes):
        flat=[d for d in("east","south") if pipes.get(go(p,d))==pipes[p]==pipes.get(go(p,BACK[d]))]
        if p[1]<-58 or not flat or p in rack or (p[0] if flat[0]=="east" else p[2])%7: continue
        col=[]; q=go(p,"down")
        while q[1]>=-60 and free(q): col.append(q); q=go(q,"down")
        if q[1]>=-60 or len(col)>14: continue
        for q in col: put(q,"create:metal_girder[axis=y]")
        n+=1
    print(len(rack),"blocks of pipe on the rack,",n,"posts"); return out
def solve():
    for n in NETS: one(*n)
def one(name,sources,goals):
    mine=[]; ends=[]
    for s in sources:
        p,d=s[0],s[1]; a=go(p,d)
        if len(s)==2: PIPES.append(f"setblock {t(a)} tfmgpetro:creative_pump[facing={d}]"); a=go(a,d)
        ends.append((a,d))
    goals=[(go(p,d),BACK[d],go(p,d,2)) for p,d in goals]
    free=set()
    for a,d in ends: free|={a,go(a,d),go(a,d,2)}
    for q,_,r in goals: free|={q,r,go(r,BACK[_])}
    def lay(p,d): pipes[p]=name; mine.append(p); PIPES.append(f"setblock {t(p)} create_massive_turbines:steam_pipe" if name=="boiler steam" else f"tw @unit steel 0 {t(p)} {d}")
    a,d=ends[0]; lay(a,d)
    for q,into,r in goals:
        for p,k in route(name,mine,r,free): lay(p,k)
        lay(q,into)
    for a,d in ends[1:]: # another source joins: walk from it to whatever lies there
        lay(a,d); best=min(mine[:-1],key=lambda m:sum(abs(m[i]-a[i]) for i in range(3))); 
        for p,k in route(name,[a],best,free):
            if p in mine: PIPES.append(f"tw @unit steel 0 {t(p)} {k}"); break
            lay(p,k)
# ---------------------------------------------------------------- the machines
B=[]; PLAN=[]; TOW={}
def unit(name,kind,n,p,front,a,b): B.append(f"tw @unit {kind} {n} {t(p)} {front}"); PLAN.append(("U",name,p)); box(name,a,b)
def tower(name,size,p,rings,outs):
    B.append(f"tw @unit tower {size} {t(p)} {rings} 3 0 {outs} head"); B.append(f"tw whole strict {t(p)}"); PLAN.append(("U",name,p)); TOW[name]=(size,p); box(name,(p[0]-1,-60,p[2]-1),(p[0]+size,-60+rings+1,p[2]+size))
def motor(name,core,to,rpm=256):
    B.append(f"tw @w motor LARGE {t(core)} {to} {rpm}"); PLAN.append(("M",name,core)); b=go(core,BACK[to],2); side=(1,0,0) if to in("north","south") else (0,0,1)
    box(name,(min(core[0],b[0])-side[0],-60,min(core[2],b[2])-side[2]),(max(core[0],b[0])+side[0],-59,max(core[2],b[2])+side[2]))
def shaft(a,b,axis):
    B.append(f"fill {t(a)} {t(b)} create:shaft[axis={axis}]"); box("shaft",a,b)
TANKS={}
def tank(name,p,fluid="minecraft:water",pct=0): B.append(f"tw tank {t(p)} {fluid} {pct}"); PLAN.append(("T",name,p)); TANKS[name]=p; box(name,p,(p[0]+4,p[1]+4,p[2]+4))
def wall(name,side,ring): # a way in or back in the middle of a tower's wall
    n,p=TOW[name]; m=(n-1)//2; y=-60+ring
    return {"north":((p[0]+m,y,p[2]),side),"south":((p[0]+m,y,p[2]+n-1),side),"west":((p[0],y,p[2]+m),side),"east":((p[0]+n-1,y,p[2]+n//2),side)}[side]
def inlet(name): p=TANKS[name]; return ((p[0]+2,-58,p[2]+4),"south")
def outlet(name,side="east"): p=TANKS[name]; return ((p[0]+4,-59,p[2]+2),"east") if side=="east" else ((p[0],-59,p[2]+2),"west")

tower("STAB",3,(4,-60,20),14,2); B.append("fill 4 -61 21 6 -61 21 create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}"); shaft((4,-60,18),(4,-60,19),"z"); motor("M-STAB",(4,-60,17),"south")
tower("GAS-0",4,(4,-60,34),14,4); B.append("fill 5 -61 35 6 -61 36 create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}"); shaft((4,-60,32),(4,-60,33),"z"); motor("M-GAS-0",(4,-60,31),"south")
# the heater in front of it: hot crude needs no burners, and a 4 x 4 tower does what took a 5 x 5 one
unit("HEATER","FURNACE",2,(13,-60,34),"south",(13,-60,32),(18,-39,34)); shaft((13,-60,35),(13,-60,38),"z")
unit("PRE","EXCHANGER",1,(25,-60,36),"south",(23,-60,34),(27,-58,36))
# a boiler: 3 x 3 x 4 tanks of Create with water and nine blaze burners, a Steam Export Pipe on it and nothing that turns
BOIL=(32,-60,34); B+=["fill 32 -61 34 34 -61 36 create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}","fill 32 -60 34 34 -57 36 create:fluid_tank"]; box("boiler",(30,-60,34),(34,-57,36)) # with water of its own: it uses up 10 mB per level and tick, the cooling loop has none to spare
tower("CRUDE",4,(20,-60,20),14,5)
shaft((20,-60,18),(20,-60,19),"z"); motor("M-CRUDE",(20,-60,17),"south")
FX=(44,57,70,83); FURN=["FURN-1","FURN-2","FURN-3","FURN-4"]
for n,x in zip(FURN,FX): unit(n,"FURNACE",2,(x,-60,24),"south",(x,-60,22),(x+5,-39,24)); shaft((x,-60,25),(x,-60,26),"z"); B.append(f"setblock {x} -60 27 create:gearbox[axis=y]"); box("gear",(x,-60,27),(x,-60,27))
for x in (44,70): shaft((x,-60,28),(x,-60,30),"z"); shaft((x+1,-60,27),(x+12,-60,27),"x")
unit("EXCHANGER","EXCHANGER",1,(102,-60,24),"south",(100,-60,22),(104,-58,24))
unit("QUENCH","QUENCH",6,(120,-60,20),"south",(119,-60,19),(125,-38,25)); TOW["QUENCH"]=(5,(120,-60,20)); shaft((120,-60,18),(120,-60,19),"z"); motor("M-QUENCH",(120,-60,17),"south")
tower("GAS-1",4,(144,-60,20),44,5); tower("GAS-2",4,(158,-60,20),44,5); tower("C2-1",4,(172,-60,20),62,2); tower("C3",3,(186,-60,20),74,2); tower("C2-2",4,(200,-60,20),62,2)
for a,b in ((144,158),(172,186)):
    for x in (a,b): B.append(f"setblock {x} -60 17 create:gearbox[axis=y]"); box("gear",(x,-60,17),(x,-60,17)); shaft((x,-60,18),(x,-60,19),"z")
    shaft((a+1,-60,17),(b-1,-60,17),"x"); shaft((a,-60,14),(a,-60,16),"z")
shaft((200,-60,14),(200,-60,19),"z")
def bigmotor(name,shaftpos,to):
    """Stands on the floor, its shaft two blocks up; two gearboxes bring that down to the shaft of the machine."""
    f=shaftpos; b=go(f,BACK[to],6); w=(2,0,0) if to in("north","south") else (0,0,2)
    a,c=(min(f[0],b[0])-w[0],-60,min(f[2],b[2])-w[2]),(max(f[0],b[0])+w[0],-56,max(f[2],b[2])+w[2])
    B.append(f"tw whole bigmotor {t(f)} {to} 13800 256"); box(name,a,c); BIG.append((name,f,to))
    d=go(f,to); ax="x" if to in("north","south") else "z"
    for y,q in ((-58,f"create:gearbox[axis={ax}]"),(-59,"create:shaft[axis=y]"),(-60,f"create:gearbox[axis={ax}]")): B.append(f"setblock {d[0]} {y} {d[2]} {q}")
    box("gears",(d[0],-60,d[2]),(d[0],-58,d[2]))
BIG=[]; bigmotor("M-FURN12",(44,-60,31),"north"); bigmotor("M-HEAT",(13,-60,39),"north"); bigmotor("M-FURN34",(70,-60,31),"north"); bigmotor("M-GAS",(144,-60,13),"south"); bigmotor("M-SPLIT",(172,-60,13),"south"); bigmotor("M-C2-2",(200,-60,13),"south")
unit("COOLING","COOLING",3,(24,-60,50),"south",(24,-60,46),(35,-52,50)); shaft((24,-60,51),(24,-60,52),"z"); motor("M-COOL",(24,-60,53),"north")
for n,x in (("CHILLER-1",150),("CHILLER-2",165)): unit(n,"TRAIN",1,(x,-60,50),"south",(x,-60,46),(x+4,-55,50)); shaft((x,-60,51),(x,-60,55),"z"); bigmotor("M-"+n,(x,-60,56),"north")
unit("GENERATOR","GENERATOR",1,(70,-60,60),"north",(66,-60,59),(74,-53,69)); unit("TRAFO","BIG_TRANSFORMER",1,(70,-60,82),"south",(67,-60,78),(73,-55,83)); box("duct",(69,-60,69),(71,-58,79))
# the steam turbine of Create: Massive Turbines: nine fans 5 x 5 along x, their shaft through a speed controller down to the second cooling tower
unit("COOLING-2","COOLING",3,(50,-60,50),"south",(50,-60,46),(61,-52,50)); MT="create_massive_turbines:"; ROTOR=(52,-57,63)
B+=[f"setblock {x} -57 63 {MT}huge_turbine_rotor[axis=x]" for x in range(52,61)]
PLAN.append(("S","turbine",ROTOR))
TURBINE=[f"fill 52 {a} {b} 60 {c} {d} {MT}turbine_casing keep" for a,b,c,d in ((-60,60,-60,66),(-54,60,-54,66),(-59,60,-55,60),(-59,66,-55,66))]
TURBINE+=["setblock 51 -57 63 create:shaft[axis=x]","setblock 50 -57 63 create:rotation_speed_controller[axis=x]{ScrollValue:256}","setblock 50 -56 63 create:large_cogwheel[axis=z]","fill 50 -56 53 50 -56 62 create:shaft[axis=z]","setblock 50 -56 52 create:gearbox[axis=x]","fill 50 -59 52 50 -57 52 create:shaft[axis=y]","setblock 50 -60 52 create:gearbox[axis=x]","setblock 50 -60 51 create:shaft[axis=z]"]
TURBINE+=[f"setblock 56 -57 69 {MT}steam_export_pipe[facing=north]",f"setblock 56 -57 68 {MT}steam_gauge[axis=z]",f"setblock 56 -57 67 {MT}steam_pipe[north=true,south=true]"]
box("turbine",(49,-60,60),(60,-54,66)); box("turbine",(50,-60,51),(50,-56,52)); box("turbine",(50,-56,53),(50,-56,59)); box("steam",(56,-57,67),(56,-57,69))
tank("CRUDE-OIL",(-70,-60,20),"tfmg:crude_oil",95); tank("COOLANT",(185,-60,60),"tfmg:cooling_fluid",60); tank("STEAM",(54,-60,70))
ROW=["HEAVY-OIL","DIESEL","KEROSENE","NAPHTHA","GASOLINE","BUTANE","METHANE","FUEL-OIL","PYGAS","BUTADIENE","ETHANE","ETHYLENE","PROPANE","PROPYLENE"]
AT_X=dict(zip(ROW,(4,14,24,34,44,54,64,120,130,140,74,176,206,216)))
START={"METHANE":("tfmgpetro:methane",30),"DIESEL":("tfmg:diesel",60),"ETHANE":("tfmgpetro:ethane",80)}
for i,n in enumerate(ROW): tank(n,(AT_X[n],-60,-26),*START.get(n,()))
B+=["setblock 151 -60 4 tfmgpetro:flare_base[facing=south]","fill 151 -59 4 151 -48 4 tfmgpetro:flare_stack","setblock 151 -47 4 tfmgpetro:flare_cap"]; box("flare",(151,-60,4),(151,-46,4))
B+=["setblock 8 -60 52 create:creative_fluid_tank","tw fluid 8 -60 52 minecraft:water 1000"]; box("makeup",(8,-60,52),(8,-60,52)); PLAN.append(("X","END",(0,0,0))); PLAN.pop()
B.append("tw whole line -57 -60 22 52"); PUMP=(-30,-60,22) # the terminal is eight pipes from the tank, the only pump out on the line
B+=[f"fill {PUMP[0]-1} -60 22 {PUMP[0]+1} -60 22 air",f"tw pump {t(PUMP)} STANDARD east",f"setblock {PUMP[0]} -60 24 create:creative_motor[facing=north]{{ScrollValue:256}}"]; box("line",(-8,-60,22),(-4,-60,22))

# ---------------------------------------------------------------- power poles: one pair of 13,800 V wires along the plant, every motor hangs on it
POLES={}; POST=[]
def pole(name,x,z,along):
    d=(0,1) if along=="x" else (1,0); a,b=(x-d[0],z-d[1]),(x+d[0],z+d[1]); POLES[name]=((a[0],-50,a[1]),(b[0],-50,b[1]))
    POST.extend([f"fill {x} -60 {z} {x} -52 {z} tfmg:steel_truss",f"fill {a[0]} -51 {a[1]} {b[0]} -51 {b[1]} tfmg:steel_truss",*(f"setblock {t(q)} powergrid:heavy_wire_connector[facing=up]" for q in POLES[name])])
    box("pole",(x,-60,z),(x,-52,z)); box("pole",(a[0],-51,a[1]),(b[0],-49,b[1]))
LINE=[("A",80,84,"z"),("B",80,64,"z"),("C",80,42,"x"),("D",104,42,"x"),("E",134,42,"x"),("F",134,16,"z"),("G",134,4,"x"),("H",160,4,"x"),("I",188,4,"x"),("J",57,42,"x"),("K",38,42,"x"),("L",19,42,"x"),("M",14,15,"z"),("N",158,42,"x")]
for q in LINE: pole(*q)
HANG=[("A","B"),("B","C"),("C","D"),("D","E"),("E","F"),("F","G"),("G","H"),("H","I"),("C","J"),("J","K"),("K","L"),("L","M"),("E","N")]
FEEDS={"M-CRUDE":"M","M-STAB":"M","M-GAS-0":"L","M-HEAT":"L","M-FURN12":"K","M-FURN34":"J","M-QUENCH":"F","M-GAS":"G","M-SPLIT":"H","M-C2-2":"I","M-COOL":"L","M-CHILLER-1":"N","M-CHILLER-2":"N"}

def main():
    s=None if DRY else Server()
    if DRY: x=open("/tmp/claude-1000/ports.txt").read()
    else: x=s.do(["gamerule doMobSpawning false","gamerule doDaylightCycle false","gamerule sendCommandFeedback true",*(f"forceload add {a} {b} {min(a+111,239)} {min(b+79,119)}" for a in (-80,32,144) for b in (-48,32)),*(f"fill {a} -61 {b} {min(a+63,239)} -61 {min(b+63,119)} minecraft:smooth_stone" for a in range(-80,240,64) for b in (-48,16,80))]); time.sleep(8); x=s.do(B); time.sleep(3)
    if not DRY: x+=s.do([f"tw ports {t(p)}" for k,n,p in PLAN if k=="U"]+[f"tw whole shaft {t(p)}" for k,n,p in PLAN if n in("GENERATOR",)])
    for q in re.findall(r"((?:FAILED|whole FAILED|whole shaft|whole line).*)|(Unknown or incomplete.*|Incorrect argument.*|Expected .*)",x): print("  ",*q)
    PORT={}; open("/tmp/claude-1000/ports.txt","w").write(x)
    for kind,at,role,p,side in re.findall(r"ports (\S+) (-?\d+ -?\d+ -?\d+) (\S+) at (-?\d+ -?\d+ -?\d+) to (\w+)",x): PORT.setdefault(tuple(map(int,at.split())),{}).setdefault(role,[]).append((tuple(map(int,p.split())),side))
    P={n:PORT.get(p,{}) for k,n,p in PLAN if k=="U"}
    outs={n:P[n].get("OUT",[]) for n in P}; print({n:len(o) for n,o in outs.items() if o})
    gx=tuple(map(int,re.search(r"whole shaft generator .* at (-?\d+ -?\d+ -?\d+)",x)[1].split())); C=[]
    C+= [f"setblock {t(go(gx,'north'))} create:creative_motor[facing=south]{{ScrollValue:256}}",f"tw duct 70 -59 69 70 -59 78"]
    big=re.findall(r"whole bigmotor (-?\d+ -?\d+ -?\d+) shaft (-?\d+ -?\d+ -?\d+)",x)
    for (n,f,to),(a,c) in zip(BIG,big): PLAN.append(("M",n,tuple(map(int,c.split())))); print("  ",n,"shaft",c)
    # ---- the nets, shortest and most cramped first
    C+=[f"tw @unit steel 0 {x} -60 22 east" for x in range(-65,-57)]
    TWO=("GAS-1","GAS-2"); COLD=(*TWO,"C2-1","C2-2","C3"); CH=("CHILLER-1","CHILLER-2")
    net("crude",[((-4,-60,22),"east",None)],[wall("STAB","west",1)]); net("stabilized",[outs["STAB"][0]],[P["PRE"]["FEED"][0]]); net("preheated",[outs["PRE"][0]],[P["HEATER"]["FEED"][0]]); net("hot crude",[outs["HEATER"][0]],[wall("CRUDE","west",1)]); net("heater fuel",[outlet("METHANE")],[P["HEATER"]["FUEL"][0]]); net("associated",[outs["STAB"][1]],[wall("GAS-0","west",1)])
    net("hot gas",[outs[n][0] for n in FURN[::-1]],[P["EXCHANGER"]["FEED"][0]])
    net("tempered",[outs["EXCHANGER"][0]],[wall("QUENCH","west",1)])
    net("charge gas",[outs["QUENCH"][1]],[wall(n,"west",1) for n in TWO])
    net("condensate",[outs["PRE"][1]],[((33,-58,36),"south")]) # back to the boiler; into the cooling loop it would fill that up until nothing can give its warm water away
    net("steam",[outs["EXCHANGER"][1]],[inlet("STEAM")])
    solid[(35,-59,35)]="boiler steam"; net("boiler steam",[((35,-59,35),"east",None)],[*(P[n]["COOL"][0] for n in FURN),P["PRE"]["COOL"][0]])
    net("water",[outs["COOLING"][0],((8,-60,52),"east"),outs["COOLING-2"][0]],[wall("STAB","north",2),wall("GAS-0","north",2),wall("CRUDE","north",2),P["EXCHANGER"]["COOL"][0],wall("QUENCH","north",2),*(P[n]["COOL"][0] for n in CH)])
    net("warm water",[wall("STAB","south",3),wall("GAS-0","south",3),wall("CRUDE","south",3),wall("QUENCH","south",3),*(P[n]["BACK"][0] for n in CH)],[P["COOLING"]["FEED"][0],P["COOLING-2"]["FEED"][0]])
    net("fuel",[outlet("DIESEL")],[P[n]["FUEL"][0] for n in FURN])
    net("ethane feed",[outlet("ETHANE","west")],[P[n]["FEED"][0] for n in FURN])
    net("butane",[outs["GAS-0"][0]],[inlet("BUTANE")]); net("methane",[outs["GAS-0"][3]],[inlet("METHANE")])
    for i,n in enumerate(ROW[:5]): net(n.lower(),[outs["CRUDE"][i]],[inlet(n)])
    net("fuel oil",[outs["QUENCH"][0]],[inlet("FUEL-OIL")])
    net("c3",[outs[n][2] for n in TWO],[wall("C3","west",1)]); net("c2",[outs[n][3] for n in TWO],[wall("C2-1","west",1),wall("C2-2","west",1)])
    net("pygas",[outs[n][0] for n in TWO],[inlet("PYGAS")]); net("butadiene",[outs[n][1] for n in TWO],[inlet("BUTADIENE")]); net("tail gas",[outs[n][4] for n in TWO],[((151,-60,4),"north")])
    net("ethane",[outs["C2-1"][0],outs["C2-2"][0],outs["GAS-0"][2]],[inlet("ETHANE")]); net("ethylene",[outs["C2-1"][1],outs["C2-2"][1]],[inlet("ETHYLENE")]); net("propane",[outs["C3"][0],outs["GAS-0"][1]],[inlet("PROPANE")]); net("propylene",[outs["C3"][1]],[inlet("PROPYLENE")])
    net("chilled",[outs[n][0] for n in CH],[wall(n,"north",2) for n in COLD])
    net("coolant back",[wall(n,"south",3) for n in COLD],[inlet("COOLANT")]); net("coolant",[outlet("COOLANT","west")],[P[n]["FEED"][0] for n in CH])
    # ---- wires: from the transformer's upper screws along the poles, and from the nearest pole down to every motor
    at=dict((n,p) for k,n,p in PLAN); two=("red","blue"); C+=TURBINE+POST
    def wire(a,i,b,k,c): C.append(f"tw @w wire {WIRE} {t(a)} {i} {t(b)} {k} {c}")
    for i,c in enumerate(two):
        wire(at["TRAFO"],i,POLES["A"][i],0,c)
        for a,b in HANG: wire(POLES[a][i],0,POLES[b][i],0,c)
    hv=dict((m,f) for m,f,_ in BIG)
    for k,n,p in list(PLAN):
        if k!="M": continue
        if n not in hv: C.append(f"tw whole kit {t(p)} 13800")
        for i,c in enumerate(two): wire(POLES[FEEDS[n]][i],0,hv.get(n,p),i,c)
    C+=["setblock 35 -59 35 create_massive_turbines:steam_export_pipe[facing=east]","setblock 30 -60 35 create:creative_fluid_tank","setblock 31 -60 35 tfmgpetro:creative_pump[facing=east]{ScrollValue:180}","tw fluid 30 -60 35 minecraft:water 1000"]; C+=ROOM; C+=["setblock 9 -60 52 air","setblock 9 -60 52 tfmgpetro:creative_pump[facing=east]{ScrollValue:52}"] # little more than what is lost, or the cooling tower has no room for its own water
    C+=[f"tw whole fill {t(at['QUENCH'])} charge pyrolysis_fuel_oil 4000"]+[f"tw whole fill {t(at[n])} charge tfmg:propylene 8000" for n in CH]
    plan=f"{S}/{NAME}.plan"; open(plan,"w").write("\n".join(f"{k} {n} {t(p)}" for k,n,p in PLAN)+"\n")
    solve(); C+=supports(); print(len(PIPES),"pipes and pumps in",len(set(pipes.values())),"lines,",sum(n=="M" for n,_,_ in PLAN),"motors")
    if DRY: return
    x=s.do(PIPES+C+[f"tw whole plan {plan}"],90)
    for q in re.findall(r"((?:FAILED|whole FAILED).*)|(Unknown or incomplete.*|Incorrect argument.*|Expected .*)",x)[:9]: print("  ",*q)
    return s
WIRE="insulated_copper_wire"
RX,RZ=92,98; g=lambda n:(TANKS[n][0]+1,-59,TANKS[n][2]+5)
ROOM=[f"fill {RX-6} -61 {RZ-1} {RX+6} -61 {RZ+5} minecraft:polished_andesite",f"fill {RX-6} -60 {RZ-1} {RX+6} -55 {RZ-1} minecraft:deepslate_tiles",f"fill {RX-6} -60 {RZ} {RX-6} -56 {RZ+4} minecraft:light_gray_stained_glass",f"fill {RX+6} -60 {RZ} {RX+6} -56 {RZ+4} minecraft:light_gray_stained_glass",f"fill {RX-6} -55 {RZ-1} {RX+6} -55 {RZ+5} minecraft:smooth_stone_slab[type=top]",f"fill {RX-3} -55 {RZ+2} {RX+3} -55 {RZ+2} minecraft:sea_lantern"]
ROOM+=[f"setblock {RX+i} {-60+h} {RZ} tfmgpetro:lcd_panel[facing=south]" for i in range(-6,4) for h in range(5)] # one wall of 10 x 5, the computer to the right of it
GAUGED=["CRUDE-OIL",*ROW,"COOLANT","STEAM"]; ROOM+=[f"setblock {t(g(n))} tfmgpetro:tank_level_gauge[facing=south]" for n in GAUGED]
def room():
    at=dict((n,p) for k,n,p in PLAN); c=lambda p:t(p).replace(" ",",")
    # name, block, place in the picture (thousandths of the page): the flow runs from left to right in the middle
    dev=[f"{name}@{c(at[n] if n in at else g(n[3:]))},{int(x*100)},{int(y*200)}" for name,n,x,y in (
        ("HEAVY","TK-HEAVY-OIL",0,0),("DIESEL","TK-DIESEL",1,0),("KERO","TK-KEROSENE",2,0),("NAPH","TK-NAPHTHA",0,1),("GASO","TK-GASOLINE",1,1),("BUTAN","TK-BUTANE",2,1),("METHAN","TK-METHANE",2,4),("STAB","STAB",0,3),("GAS-0","GAS-0",2,3),("HEAT","HEATER",1,2.55),("PRE","PRE",0.02,3.9),
        ("TK-CRUD","TK-CRUDE-OIL",0,2),("CRUDE","CRUDE",1,1.75),("M-CRUD","M-CRUDE",1,3.4),("ETHANE","TK-ETHANE",2,2),
        *((f"FURN-{i+1}",f"FURN-{i+1}",3,i) for i in range(4)),("M-FUR12","M-FURN12",3,4),("M-FUR34","M-FURN34",3,5),
        ("EXCH","EXCHANGER",4,2),("STEAM","TK-STEAM",4,1),("QUENCH","QUENCH",5,2),("M-QUEN","M-QUENCH",5,3),("FUEL","TK-FUEL-OIL",5,1),("PYGAS","TK-PYGAS",6,0),("BUTAD","TK-BUTADIENE",7,0),
        ("GAS-1","GAS-1",6,1),("GAS-2","GAS-2",6,3),("M-GAS","M-GAS",6,4),("C2-1","C2-1",7,1),("C2-2","C2-2",7,3),("M-C2","M-C2-2",7,4),("C3","C3",8,2),("M-SPLT","M-SPLIT",8,3),
        ("ETHYL","TK-ETHYLENE",8,1),("PROPY","TK-PROPYLENE",9,2),("PROPA","TK-PROPANE",9,3),
        ("CT-1","COOLING",0,4),("M-COOL","M-COOL",0,5),("CT-2","COOLING-2",1,4),("POWER","GENERATOR",1,5),("TRAFO","TRAFO",2,5),
        ("COOL","TK-COOLANT",5,5),("CH-1","CHILLER-1",6,5),("M-CH1","M-CHILLER-1",7,5),("CH-2","CHILLER-2",8,5),("M-CH2","M-CHILLER-2",9,5))]
    dev+=["TK-CRUD>STAB","STAB>HEAT","HEAT>CRUDE","STAB>GAS-0","GAS-0>METHAN","GAS-0>ETHANE","CRUDE>GASO","GASO>DIESEL","GASO>NAPH","DIESEL>HEAVY","DIESEL>KERO"]+[f"ETHANE>FURN-{i}" for i in range(1,5)]+[f"FURN-{i}>EXCH" for i in range(1,5)]+"EXCH>STEAM EXCH>QUENCH QUENCH>FUEL QUENCH>GAS-1 QUENCH>GAS-2 GAS-1>C2-1 GAS-2>C2-2 GAS-1>PYGAS C2-1>BUTAD C2-1>ETHYL C2-2>C3 C3>PROPY PROPY>PROPA POWER>TRAFO COOL>CH-1".split()
    tk=lambda n:{"ETHYLENE":"ETHYL","CRUDE-OIL":"TK-CRUD","GASOLINE":"GASO"}[n]
    rules=[f'rule "Ethylene full"|when {tk("ETHYLENE")} > 80|{"|".join(f"set FURN-{i}.on 0" for i in range(1,5))}|end',f'rule "Room again"|when {tk("ETHYLENE")} < 60|{"|".join(f"set FURN-{i}.on 1" for i in range(1,5))}|end',f'rule "Crude runs low"|when {tk("CRUDE-OIL")} < 10 for 3s|alarm high "Crude at {{{tk("CRUDE-OIL")}.level}}%"|end',f'rule "Gasoline nearly full"|when {tk("GASOLINE")} > 95|alarm high "Gasoline at {{{tk("GASOLINE")}.level}}%"|end']
    return f"tw ready {RX+5} -60 {RZ} Ethylene_plant {';'.join(dev)} "+"||".join(rules)
def read(x,label):
    r={}
    for k,n,v in re.findall(rf"whole {label} (\w) (\S+) (.*)",x): r[n]={"kind":k,**dict(q.split("=",1) for q in v.split("|") if "=" in q),"raw":v}
    return r
def run(s,label,minutes,reset=True):
    ticks=int(minutes*1200); s.do((["tw whole reset"] if reset else [])+[f"tw whole say {label}-0"]); a=read(s.text(),label+"-0"); s.pos=os.path.getsize(s.logf)
    s.p.stdin.write(f"tick sprint {ticks}\n".encode()); s.p.stdin.flush(); m=s.wait(r"Sprint completed with (\S+) ticks per second, or (\S+) ms per tick",900)
    b=read(s.do([f"tw whole say {label}"]),label); return a,b,float(m[2])
def held(q): m=re.match(r"(\S+):(\d+)",q.get("holds","-")); return (m[1],int(m[2])) if m else ("-",0)
def show(a,b):
    for n,q in b.items():
        if q["kind"]=="U": print(f"{n:10} works {q.get('share','?'):>5}%  {q.get('rate','')} mB/t  now: {q.get('now')}  in {q.get('feed')} cool {q.get('cool')} back {q.get('back')} out {q.get('out')}  {'' if float(q.get('share',0))>95 else q.get('why','')[:200]}")
        elif q["kind"]=="M": print(f"{n:10} works {q.get('share','?'):>5}%  {q.get('rpm')} RPM  load {q.get('load')}%  {q.get('low')} to {q.get('high')} V  trips {q.get('trips')}  {q.get('now')} {'' if float(q.get('share',0))>95 else q.get('why','')[:160]}")
        elif q["kind"]=="T": f,v=held(q); print(f"{n:10} {f} {v:,} mB ({v-held(a.get(n,{}))[1]:+,})")
        else: print(n,q["raw"])
# ---------------------------------------------------------------- the verdict
RESULT=[]
def ok(name,good,info=""): RESULT.append(good); print(("  ok    " if good else "  WRONG ")+name+(f": {info}" if info else ""),flush=True)
AT=lambda n: dict((q,p) for k,q,p in PLAN)[n]
FLOW=["STAB","GAS-0","PRE","HEATER","CRUDE",*FURN,"EXCHANGER","QUENCH","GAS-1","GAS-2","C2-1","C2-2","C3","COOLING","COOLING-2","CHILLER-1","CHILLER-2"]
def running(b,what="",least=90,but=()):
    for n in FLOW:
        if n not in but: q=b[n]; ok(f"{what}{n} works",float(q["share"])>=least and q["trips"]=="0",f"{q['share']}% of the time, {q['rate']} mB per tick"+("" if float(q["share"])>=least else f"; {q['why'][:160]}"))
    no=[n for n in("STAB","GAS-0","CRUDE","QUENCH","GAS-1","GAS-2","C2-1","C2-2","C3") if n not in but and b[n]["cool"]=="-"]; ok(f"{what}every tower has its cooling",not no,", ".join(no))
    for n,q in b.items():
        if q["kind"]=="M" and n not in but: ok(f"{what}{n} turns",float(q["share"])>=least and q["trips"]=="0",f"{q['rpm']} RPM, load {q['load']}%, {q['low']} to {q['high']} V"+("" if float(q["share"])>=least else f"; {q['why'][:160]}"))
def dry(b,what): z=b["leaks"]["raw"]; ok(f"{what}nothing leaks","n=0" in z,z)
WANT=dict(zip(ROW,["tfmg:heavy_oil","tfmg:diesel","tfmg:kerosene","tfmg:naphtha","tfmg:gasoline","tfmg:butane","methane","pyrolysis_fuel_oil","pyrolysis_gasoline","butadiene","ethane","tfmg:ethylene","tfmg:propane","tfmg:propylene"]))
def judge(a,b,ticks):
    d={n:held(b[n])[1]-held(a[n])[1] for n in b if b[n]["kind"]=="T"}; fl={n:held(b[n])[0] for n in d}
    want=dict(zip(ROW,["heavy_oil","diesel","kerosene","naphtha","gasoline","butane","methane","pyrolysis_fuel_oil","pyrolysis_gasoline","butadiene","ethane","ethylene","propane","propylene"]))
    for n,f in want.items(): ok(f"tank {n} gets {f}",fl[n]==f and (d[n]>0 or n in("ETHANE","DIESEL")),f"{fl[n]} {d[n]:+,} mB")
    rate=lambda n: float(b[n]["rate"])*float(b[n]["share"])/100*ticks; each=lambda f: sum(f(n) for n in FURN)
    inside=lambda q,f: each(lambda n: int((re.search(r":(\d+)",q[n][f]) or [0,0])[1]))
    raw,crude,gas=rate("STAB"),rate("CRUDE"),rate("GAS-0"); made=sum(d[n] for n in ROW[:5]); fuel=each(lambda n: 8*ticks*float(b[n]["share"])/100)+inside(b,"fuel")-inside(a,"fuel"); used=each(rate)+inside(b,"feed")-inside(a,"feed")
    ok("the stabilizer gives nine tenths crude and three tenths gas",abs(crude-.9*raw)<.03*raw and abs(gas-.3*raw)<.02*raw,f"{raw:,.0f} mB raw, {crude:,.0f} into the crude tower, {gas:,.0f} into the gas tower")
    ok("stabilized crude in = products out",abs(made+fuel-crude)<0.015*crude,f"{crude:,.0f} mB; {made:,} in tanks + {fuel:,.0f} burned = {(made+fuel)/crude*100:.1f}%")
    tank=lambda q: int((re.search(r":(\d+)",q["HEATER"]["fuel"]) or [0,0])[1]); hot=20/3*ticks*float(b["HEATER"]["share"])/100+tank(b)-tank(a)
    ok("butane and methane of the gas",abs(d["BUTANE"]-.075*gas)<.01*gas and abs(d["METHANE"]+hot-.55*gas)<.02*gas,f"{d['BUTANE']:,} and {d['METHANE']+hot:,.0f} of {gas:,.0f} mB, {hot:,.0f} of it burned in the crude heater")
    back=d["ETHANE"]+used-.25*gas; d["PROPANE"]-=.125*gas
    ok("ethylene to ethane is 3 to 1",2.8<d["ETHYLENE"]/max(1,back)<3.2,f"{d['ETHYLENE']/max(1,back):.2f}, {used:,.0f} mB ethane cracked, {back:,.0f} back, {.25*gas:,.0f} more out of the crude")
    ok("propylene to propane is 5.7 to 1",5.2<d["PROPYLENE"]/max(1,d["PROPANE"])<6.2,f"{d['PROPYLENE']/max(1,d['PROPANE']):.2f}")
    ok("the boiler steams furnaces and preheater through steam pipes",all("steam" in b[n]["cool"] for n in(*FURN,"PRE")),", ".join(f"{n} {b[n]['cool']}" for n in(*FURN,"PRE")))
    st=b["turbine"]["raw"]; ok("the steam turns the second cooling tower",float(b["COOLING-2"].get("speed","256") or 0)>=0 and "rpm=0.0" not in st and "steam=0.0" not in st,st)
    ok("the steam tank settles instead of filling up",held(b["STEAM"])[0]=="steam" and held(b["STEAM"])[1]<30000,f"{held(a['STEAM'])[1]:,} to {held(b['STEAM'])[1]:,} mB")
    loop=lambda q: held(q["COOLANT"])[1]+sum(int(m[1]) for n in FLOW for f in("feed","cool","back","out") for m in re.finditer(r"(?:cooling_fluid|chilled_coolant):(\d+)",q[n][f]))
    ok("coolant loop loses and gains nothing",abs(loop(b)-loop(a))<=0.002*loop(a)+200,f"{loop(a):,} to {loop(b):,} mB")
    low=[n for n,q in b.items() if q["kind"]=="M" and float(q["low"])<0.93*float(q["high"])]; ok("volts hold still",not low,", ".join(low))
def phase(s,title,do,mins,undo=(),after=3,but=(),look=None):
    print(f"\n{title}"); s.do([f"tw whole level {t(AT('CRUDE-OIL'))} tfmg:crude_oil 95"]+[f"tw whole level {t(AT(n))} {f} {95 if n in("ETHANE","DIESEL") else 30 if n=="METHANE" else 10}" for n,f in WANT.items()]+list(do)); a,b,ms=run(s,"p",mins); look(a,b); dry(b,"  meanwhile ")
    s.do(list(undo)); run(s,"q",after); a,b,ms=run(s,"r",1.5); bad0=len([x for x in RESULT if not x]); running(b,"  afterwards ",80,but); dry(b,"  afterwards ")
ROOMSAID=[]
def main_run():
    s=main()
    s.do(["tw whole reset"]); time.sleep(1); ROOMSAID.append(s.do([room()]))
    print("\nwarming up"); a,b,ms=run(s,"warm",4)
    if "show" in sys.argv: show(a,b)
    s.do([f"tw whole level {t(AT('CRUDE-OIL'))} tfmg:crude_oil 95"])
    print(f"\nsteady run, {MIN:g} minutes of game time"); a,b,ms=run(s,"steady",MIN); running(b); judge(a,b,MIN*1200); dry(b,""); ok("easy on the server",ms<10,f"{ms} ms per tick with the whole pack"); 
    if "show" in sys.argv: show(a,b)
    if "quick" in sys.argv: s.stop(); return
    gx=go(AT("GENERATOR"),"up",3); turbine=f"setblock {t(go(gx,'north'))} create:creative_motor[facing=south]{{ScrollValue:256}}"
    stopped=lambda b: [n for n,q in b.items() if q["kind"]=="M" and float(q["rpm"])!=0]
    phase(s,"the turbine is gone for a minute",[f"setblock {t(go(gx,'north'))} air"],1,[turbine],look=lambda a,b: ok("  every motor stands",not stopped(b),", ".join(stopped(b))))
    p=AT("GASOLINE")
    phase(s,"the gasoline tank is full",[f"tw whole level {t(p)} tfmg:gasoline 100"],2,[f"tw whole level {t(p)} tfmg:gasoline 5"],look=lambda a,b: (ok("  the crude tower waits and says why","full" in (b["CRUDE"]["now"]+b["CRUDE"]["why"]).lower() or float(b["CRUDE"]["share"])<50,b["CRUDE"]["now"]),ok("  not one drop more in the tank",held(b["GASOLINE"])[1]==held(a["GASOLINE"])[1])))
    phase(s,"no cooling: the fan stands and nobody adds water",[f"tw whole motor {t(AT('M-COOL'))} 0","setblock 8 -60 52 air"],3,[f"tw whole motor {t(AT('M-COOL'))} 256","setblock 8 -60 52 create:creative_fluid_tank","tw fluid 8 -60 52 minecraft:water 1000"],4,look=lambda a,b: ok("  the plant slows down and nothing trips",all(b[n]["trips"]=="0" for n in FLOW),f"crude {b['CRUDE']['rate']} mB per tick, {b['CRUDE']['now']}"))
    off=f"{PUMP[0]} -60 24"; phase(s,"the only pump of the pipeline stands still",[f"setblock {off} air","tick sprint 40"],5,[f"setblock {off} create:creative_motor[facing=north]{{ScrollValue:256}}"],3,look=lambda a,b: ok("  not a drop leaves the crude tank",held(b["CRUDE-OIL"])[1]==held(a["CRUDE-OIL"])[1],f"{held(a['CRUDE-OIL'])[1]:,} to {held(b['CRUDE-OIL'])[1]:,} mB"))
    p=AT("CRUDE-OIL")
    phase(s,"the crude runs out",[f"tw whole level {t(p)} tfmg:crude_oil 0"],5,[f"tw whole level {t(p)} tfmg:crude_oil 95"],3,look=lambda a,b: ok("  pipeline and terminals run empty, some 300 buckets later the tower waits","crude_oil" not in b["STAB"]["feed"] or float(b["STAB"]["share"])<100,b["STAB"]["now"]))
    # the control room
    x=ROOMSAID[0]; print(); print("the control room"); ok("  computer linked, program runs","program runs" in x and "NOTHING" not in x,"; ".join(re.findall(r"ready[: ].*",x))[:200])
    p=AT("ETHYLENE"); phase(s,"ethylene over 80%: the rule stops the furnace",[f"tw whole level {t(p)} tfmg:ethylene 90"],1.5,[f"tw whole level {t(p)} tfmg:ethylene 20"],3,look=lambda a,b: ok("  the furnaces are held",all(float(b[n]["share"])<40 for n in FURN),b["FURN-1"]["now"]))
    # save, stop, start again
    print("\nthe server is restarted"); s.do(["tw whole say before"]); a=read(s.text(),"before"); plan=f"{S}/{NAME}.plan"; s.stop(); s=Server(keep=True); s.do([f"tw whole plan {plan}"]); time.sleep(8); s.do(["tw whole say after"]); b=read(s.text(),"after")
    d=[f"{n} {held(b[n])[1]-held(a[n])[1]:+,}" for n in a if a[n]["kind"]=="T" and abs(held(b[n])[1]-held(a[n])[1])>20000 or a[n]["kind"]=="T" and held(a[n])[0]!=held(b[n])[0]]; ok("  the tanks hold what they held",not d,", ".join(d))
    run(s,"q",2); _,b,ms=run(s,"r",1.5); running(b,"  afterwards ",80); dry(b,"  afterwards "); s.stop()
if __name__=="__main__":
    if DRY: main(); sys.exit()
    main_run(); e=[x for x in re.findall(r".*ERROR.*",open(f"{S}/run-{NAME}.log",errors="replace").read()) if "tfmgpetro" in x.lower()]; ok("no errors of ours in the log",not e,e[0][:200] if e else ""); n=RESULT.count(False); print(f"\n{len(RESULT)-n} ok, {n} wrong"); sys.exit(n>0)
