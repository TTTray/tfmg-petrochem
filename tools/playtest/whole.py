#!/usr/bin/env python3
"""A whole plant, built, piped, powered, run and judged without anybody at the keyboard. Needs the test build (tw commands) in the pack server.
whole.py [name] [minutes]: crude through a pipeline with one pump out on the line > crude tower with its six products; ethane > three cabin furnaces > exchanger > quench > charge gas tower > C2 and C3 splitters,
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
LO,HI=(-8,-60,-34),(168,22,112)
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
def route(net,starts,goal,free):
    """From any of the cells to the goal; not beside machines or other pipes except at the ends."""
    h=lambda p:sum(abs(p[i]-goal[i]) for i in range(3)); todo=[(h(p),0,p,None) for p in starts]; heapq.heapify(todo); came={}; cost={p:0 for p in starts}; n=0
    while todo:
        f,g,p,d=heapq.heappop(todo)
        if p==goal: break
        if g>cost.get(p,1e9): continue
        n+=1
        if n>900000: break
        for k,v in DIR.items():
            q=(p[0]+v[0],p[1]+v[1],p[2]+v[2])
            if q not in cost and bad(q,net,free): continue
            c=g+1+(0.4 if d and d!=k else 0)+(0.02*(q[1]+60))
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
    def lay(p,d): pipes[p]=name; mine.append(p); PIPES.append(f"tw @unit steel 0 {t(p)} {d}")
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
    B.append(f"tw @unit tower {size} {t(p)} {rings} 3 0 {outs} head"); PLAN.append(("U",name,p)); TOW[name]=(size,p); box(name,(p[0]-1,-60,p[2]-1),(p[0]+size,-60+rings+1,p[2]+size))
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

tower("CRUDE",5,(20,-60,20),14,6); B.append("fill 21 -61 21 23 -61 23 create:blaze_burner[blaze=kindled]{isCreative:1b,fuelLevel:1,burnTimeRemaining:5000}")
shaft((20,-60,18),(20,-60,19),"z"); motor("M-CRUDE",(20,-60,17),"south")
unit("FURNACE","FURNACE",3,(44,-60,24),"south",(44,-60,22),(52,-39,24)); shaft((44,-60,25),(44,-60,30),"z")
unit("EXCHANGER","EXCHANGER",1,(64,-60,24),"south",(62,-60,22),(66,-58,24))
unit("QUENCH","QUENCH",6,(82,-60,20),"south",(81,-60,19),(87,-38,25)); TOW["QUENCH"]=(5,(82,-60,20)); shaft((82,-60,18),(82,-60,19),"z"); motor("M-QUENCH",(82,-60,17),"south")
tower("GAS",4,(106,-60,20),44,5); shaft((106,-60,14),(106,-60,19),"z")
tower("C2",4,(132,-60,20),62,2); tower("C3",3,(146,-60,20),74,2)
for x in (132,146): B.append(f"setblock {x} -60 17 create:gearbox[axis=y]"); box("gear",(x,-60,17),(x,-60,17)); shaft((x,-60,18),(x,-60,19),"z")
shaft((133,-60,17),(145,-60,17),"x"); shaft((127,-60,17),(131,-60,17),"x")
def bigmotor(name,shaftpos,to):
    """Stands on the floor, its shaft two blocks up; two gearboxes bring that down to the shaft of the machine."""
    f=shaftpos; b=go(f,BACK[to],6); w=(2,0,0) if to in("north","south") else (0,0,2)
    a,c=(min(f[0],b[0])-w[0],-60,min(f[2],b[2])-w[2]),(max(f[0],b[0])+w[0],-56,max(f[2],b[2])+w[2])
    B.append(f"tw whole bigmotor {t(f)} {to} 13800 256"); box(name,a,c); BIG.append((name,f,to))
    d=go(f,to); ax="x" if to in("north","south") else "z"
    for y,q in ((-58,f"create:gearbox[axis={ax}]"),(-59,"create:shaft[axis=y]"),(-60,f"create:gearbox[axis={ax}]")): B.append(f"setblock {d[0]} {y} {d[2]} {q}")
    box("gears",(d[0],-60,d[2]),(d[0],-58,d[2]))
BIG=[]; bigmotor("M-SPLIT",(126,-60,17),"east"); bigmotor("M-FURN",(44,-60,31),"north"); bigmotor("M-GAS",(106,-60,13),"south")
unit("COOLING","COOLING",3,(24,-60,50),"south",(24,-60,46),(35,-52,50)); shaft((24,-60,51),(24,-60,52),"z"); motor("M-COOL",(24,-60,53),"north")
unit("CHILLER","TRAIN",1,(116,-60,50),"south",(116,-60,46),(120,-55,50)); shaft((116,-60,51),(116,-60,55),"z"); bigmotor("M-CHILL",(116,-60,56),"north")
unit("GENERATOR","GENERATOR",1,(70,-60,60),"north",(66,-60,59),(74,-53,69)); unit("TRAFO","BIG_TRANSFORMER",1,(70,-60,82),"south",(67,-60,78),(73,-55,83)); box("duct",(69,-60,69),(71,-58,79))
tank("CRUDE-OIL",(-70,-60,20),"tfmg:crude_oil",95); tank("COOLANT",(134,-60,60),"tfmg:cooling_fluid",40)
ROW=["HEAVY-OIL","DIESEL","KEROSENE","NAPHTHA","GASOLINE","LPG","STEAM","FUEL-OIL","PYGAS","BUTADIENE","ETHANE","ETHYLENE","PROPANE","PROPYLENE"]
START={"DIESEL":("tfmg:diesel",40),"ETHANE":("tfmgpetro:ethane",80)}
for i,n in enumerate(ROW): tank(n,(4+i*10,-60,-26),*START.get(n,()))
B+=["setblock 100 -60 4 tfmgpetro:flare_base[facing=south]","fill 100 -59 4 100 -48 4 tfmgpetro:flare_stack","setblock 100 -47 4 tfmgpetro:flare_cap"]; box("flare",(100,-60,4),(100,-46,4))
B+=["setblock 8 -60 44 create:creative_fluid_tank","tw fluid 8 -60 44 minecraft:water 1000"]; box("makeup",(8,-60,44),(8,-60,44)); PLAN.append(("X","END",(0,0,0))); PLAN.pop()
B.append("tw whole line -57 -60 22 52"); PUMP=(-30,-60,22) # the terminal is eight pipes from the tank, the only pump out on the line
B+=[f"fill {PUMP[0]-1} -60 22 {PUMP[0]+1} -60 22 air",f"tw pump {t(PUMP)} STANDARD east",f"setblock {PUMP[0]} -60 24 create:creative_motor[facing=north]{{ScrollValue:256}}"]; box("line",(-8,-60,22),(-4,-60,22))

def main():
    s=None if DRY else Server()
    if DRY: x=open("/tmp/claude-1000/ports.txt").read()
    else: x=s.do(["gamerule doMobSpawning false","gamerule doDaylightCycle false","gamerule sendCommandFeedback true",*(f"forceload add {a} {b} {min(a+111,175)} {min(b+79,119)}" for a in (-80,32,144) for b in (-48,32)),*(f"fill {a} -61 {b} {min(a+63,175)} -61 {min(b+63,119)} minecraft:smooth_stone" for a in range(-80,176,64) for b in (-48,16,80))]); time.sleep(8); x=s.do(B); time.sleep(3)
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
    net("hot gas",[outs["FURNACE"][0]],[P["EXCHANGER"]["FEED"][0]])
    net("tempered",[outs["EXCHANGER"][0]],[wall("QUENCH","west",1)])
    net("crude",[((-4,-60,22),"east",None)],[wall("CRUDE","west",1)])
    net("charge gas",[outs["QUENCH"][1]],[wall("GAS","west",1)])
    net("water",[outs["COOLING"][0],((8,-60,44),"east")],[wall("CRUDE","north",2),P["FURNACE"]["COOL"][0],P["EXCHANGER"]["COOL"][0],wall("QUENCH","north",2),P["CHILLER"]["COOL"][0]])
    net("warm water",[wall("CRUDE","south",3),wall("QUENCH","south",3),P["CHILLER"]["BACK"][0]],[P["COOLING"]["FEED"][0]])
    net("diesel",[outs["CRUDE"][1]],[inlet("DIESEL")]); net("fuel",[outlet("DIESEL")],[P["FURNACE"]["FUEL"][0]])
    net("heavy oil",[outs["CRUDE"][0]],[inlet("HEAVY-OIL")])
    for i,n in ((2,"KEROSENE"),(3,"NAPHTHA"),(4,"GASOLINE"),(5,"LPG")): net(n.lower(),[outs["CRUDE"][i]],[inlet(n)])
    net("ethane feed",[outlet("ETHANE","west")],[P["FURNACE"]["FEED"][0]])
    net("steam",[outs["EXCHANGER"][1]],[inlet("STEAM")]); net("fuel oil",[outs["QUENCH"][0]],[inlet("FUEL-OIL")])
    g=outs["GAS"]; net("c3",[g[2]],[wall("C3","west",1)]); net("c2",[g[3]],[wall("C2","west",1)]); net("pygas",[g[0]],[inlet("PYGAS")]); net("butadiene",[g[1]],[inlet("BUTADIENE")]); net("tail gas",[g[4]],[((100,-60,4),"north")])
    net("ethane",[outs["C2"][0]],[inlet("ETHANE")]); net("ethylene",[outs["C2"][1]],[inlet("ETHYLENE")]); net("propane",[outs["C3"][0]],[inlet("PROPANE")]); net("propylene",[outs["C3"][1]],[inlet("PROPYLENE")])
    net("chilled",[outs["CHILLER"][0]],[wall("GAS","north",2),wall("C2","north",2),wall("C3","north",2)])
    net("coolant back",[wall("GAS","south",3),wall("C2","south",3),wall("C3","south",3)],[inlet("COOLANT")]); net("coolant",[outlet("COOLANT","west")],[P["CHILLER"]["FEED"][0]])
    # ---- wires: 480 V to the large motors, 13,800 V to the two big ones
    trafo=dict((n,p) for k,n,p in PLAN)["TRAFO"]
    for k,n,p in PLAN:
        if k!="M": continue
        hv=[f for m,f,_ in BIG if m==n]
        for i,c in enumerate(("red","blue")): C.append(f"tw @w wire {WIRE} {t(trafo)} {i if hv else i+2} {t(hv[0] if hv else p)} {i} {c}")
    C+=ROOM; C+=["setblock 9 -60 44 air","setblock 9 -60 44 tfmgpetro:creative_pump[facing=east]{ScrollValue:60}"] # little more than what is lost, or the cooling tower has no room for its own water
    C+=[f"tw whole fill {t(dict((n,p) for k,n,p in PLAN)['QUENCH'])} charge pyrolysis_fuel_oil 4000",f"tw whole fill {t(dict((n,p) for k,n,p in PLAN)['CHILLER'])} charge tfmg:propane 8000"]
    plan=f"{S}/{NAME}.plan"; open(plan,"w").write("\n".join(f"{k} {n} {t(p)}" for k,n,p in PLAN)+"\n")
    solve(); print(len(PIPES),"pipes and pumps in",len(set(pipes.values())),"lines,",sum(n=="M" for n,_,_ in PLAN),"motors")
    if DRY: return
    x=s.do(PIPES+C+[f"tw whole plan {plan}"],90)
    for q in re.findall(r"((?:FAILED|whole FAILED).*)|(Unknown or incomplete.*|Incorrect argument.*|Expected .*)",x)[:9]: print("  ",*q)
    return s
WIRE="insulated_copper_wire"
RX,RZ=92,98; g=lambda n:(TANKS[n][0]+1,-59,TANKS[n][2]+5)
ROOM=[f"fill {RX-6} -61 {RZ-1} {RX+6} -61 {RZ+5} minecraft:polished_andesite",f"fill {RX-6} -60 {RZ-1} {RX+6} -56 {RZ-1} minecraft:deepslate_tiles",f"fill {RX-6} -60 {RZ} {RX-6} -57 {RZ+4} minecraft:light_gray_stained_glass",f"fill {RX+6} -60 {RZ} {RX+6} -57 {RZ+4} minecraft:light_gray_stained_glass",f"fill {RX-6} -56 {RZ-1} {RX+6} -56 {RZ+5} minecraft:smooth_stone_slab[type=top]",f"fill {RX-3} -56 {RZ+2} {RX+3} -56 {RZ+2} minecraft:sea_lantern"]
ROOM+=[f"setblock {RX+i} {-60+h} {RZ} tfmgpetro:lcd_panel[facing=south]" for i in range(-5,4) for h in range(4)] # one wall of 9 x 4, the computer to the right of it
GAUGED=["CRUDE-OIL",*ROW,"COOLANT"]; ROOM+=[f"setblock {t(g(n))} tfmgpetro:tank_level_gauge[facing=south]" for n in GAUGED]
def room():
    at=dict((n,p) for k,n,p in PLAN); c=lambda p:t(p).replace(" ",",")
    # name, block, place in the picture (thousandths of the page): the flow runs from left to right in the middle
    dev=[f"{name}@{c(at[n] if n in at else g(n[3:]))},{x*125},{y*250}" for name,n,x,y in (
        ("TK-CRUD","TK-CRUDE-OIL",0,2),("CRUDE","CRUDE",1,2),("ETHANE","TK-ETHANE",2,2),("FURN","FURNACE",3,2),("EXCH","EXCHANGER",4,2),("QUENCH","QUENCH",5,2),("GASTWR","GAS",6,2),("C2","C2",7,2),("C3","C3",8,2),
        ("HEAVY","TK-HEAVY-OIL",0,0),("DIESEL","TK-DIESEL",1,0),("KERO","TK-KEROSENE",2,0),("NAPH","TK-NAPHTHA",0,1),("GASO","TK-GASOLINE",1,1),("LPG","TK-LPG",2,1),("STEAM","TK-STEAM",4,1),("FUEL","TK-FUEL-OIL",5,1),("PYGAS","TK-PYGAS",5,0),("BUTAD","TK-BUTADIENE",6,1),
        ("ETHYL","TK-ETHYLENE",7,1),("PROPY","TK-PROPYLENE",8,1),("PROPA","TK-PROPANE",8,0),
        ("M-CRUD","M-CRUDE",1,3),("M-FURN","M-FURN",3,3),("M-QUEN","M-QUENCH",5,3),("M-GAS","M-GAS",6,3),("M-SPLT","M-SPLIT",7,3),
        ("COOLTW","COOLING",0,4),("M-COOL","M-COOL",1,4),("POWER","GENERATOR",3,4),("TRAFO","TRAFO",4,4),("COOL","TK-COOLANT",6,4),("CHILL","CHILLER",7,4),("M-CHIL","M-CHILL",8,4))]
    dev+=["TK-CRUD>CRUDE"]+[f"CRUDE>{q}" for q in ("DIESEL","GASO")]+["GASO>NAPH","GASO>LPG","DIESEL>HEAVY","DIESEL>KERO"]+"ETHANE>FURN FURN>EXCH EXCH>QUENCH EXCH>STEAM QUENCH>GASTWR QUENCH>FUEL FUEL>PYGAS GASTWR>BUTAD GASTWR>C2 C2>C3 C2>ETHYL C3>PROPY PROPY>PROPA POWER>TRAFO COOL>CHILL".split()
    tk=lambda n:{"ETHYLENE":"ETHYL","CRUDE-OIL":"TK-CRUD","GASOLINE":"GASO"}[n]
    rules=[f'rule "Ethylene full"|when {tk("ETHYLENE")} > 80|set FURN.on 0|end',f'rule "Room again"|when {tk("ETHYLENE")} < 60|set FURN.on 1|end',f'rule "Crude runs low"|when {tk("CRUDE-OIL")} < 10 for 3s|alarm high "Crude at {{{tk("CRUDE-OIL")}.level}}%"|end',f'rule "Gasoline nearly full"|when {tk("GASOLINE")} > 95|alarm high "Gasoline at {{{tk("GASOLINE")}.level}}%"|end']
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
FLOW=["CRUDE","FURNACE","EXCHANGER","QUENCH","GAS","C2","C3","COOLING","CHILLER"]
def running(b,what="",least=90,but=()):
    for n in FLOW:
        if n not in but: q=b[n]; ok(f"{what}{n} works",float(q["share"])>=least and q["trips"]=="0",f"{q['share']}% of the time, {q['rate']} mB per tick"+("" if float(q["share"])>=least else f"; {q['why'][:160]}"))
    no=[n for n in("CRUDE","QUENCH","GAS","C2","C3") if n not in but and b[n]["cool"]=="-"]; ok(f"{what}every tower has its cooling",not no,", ".join(no))
    for n,q in b.items():
        if q["kind"]=="M" and n not in but: ok(f"{what}{n} turns",float(q["share"])>=least and q["trips"]=="0",f"{q['rpm']} RPM, load {q['load']}%, {q['low']} to {q['high']} V"+("" if float(q["share"])>=least else f"; {q['why'][:160]}"))
def dry(b,what): z=b["leaks"]["raw"]; ok(f"{what}nothing leaks","n=0" in z,z)
WANT=dict(zip(ROW,["tfmg:heavy_oil","tfmg:diesel","tfmg:kerosene","tfmg:naphtha","tfmg:gasoline","tfmg:lpg","steam","pyrolysis_fuel_oil","pyrolysis_gasoline","butadiene","ethane","tfmg:ethylene","tfmg:propane","tfmg:propylene"]))
def judge(a,b,ticks):
    d={n:held(b[n])[1]-held(a[n])[1] for n in b if b[n]["kind"]=="T"}; fl={n:held(b[n])[0] for n in d}
    want=dict(zip(ROW,["heavy_oil","diesel","kerosene","naphtha","gasoline","lpg","steam","pyrolysis_fuel_oil","pyrolysis_gasoline","butadiene","ethane","ethylene","propane","propylene"]))
    for n,f in want.items(): ok(f"tank {n} gets {f}",fl[n]==f and (d[n]>0 or n in("ETHANE","DIESEL")),f"{fl[n]} {d[n]:+,} mB")
    rate=lambda n: float(b[n]["rate"])*float(b[n]["share"])/100*ticks
    inside=lambda q,f: int((re.search(r":(\d+)",q["FURNACE"][f]) or [0,0])[1])
    crude=rate("CRUDE"); made=sum(d[n] for n in ROW[:6]); fuel=15*ticks*float(b["FURNACE"]["share"])/100+inside(b,"fuel")-inside(a,"fuel"); used=rate("FURNACE")+inside(b,"feed")-inside(a,"feed")
    ok("crude in = products out",abs(made+fuel-crude)<0.01*crude,f"{crude:,.0f} mB crude; {made:,} in tanks + {fuel:,.0f} burned = {(made+fuel)/crude*100:.1f}%")
    ok("ethylene to ethane is 3 to 1",2.8<d["ETHYLENE"]/max(1,d["ETHANE"]+used)<3.2,f"{d['ETHYLENE']/max(1,d['ETHANE']+used):.2f}, {used:,.0f} mB ethane cracked, {d['ETHANE']+used:,.0f} back")
    ok("propylene to propane is 5.7 to 1",5.2<d["PROPYLENE"]/max(1,d["PROPANE"])<6.2,f"{d['PROPYLENE']/max(1,d['PROPANE']):.2f}")
    loop=lambda q: held(q["COOLANT"])[1]+sum(int(m[1]) for n in FLOW for f in("feed","cool","back","out") for m in re.finditer(r"(?:cooling_fluid|chilled_coolant):(\d+)",q[n][f]))
    ok("coolant loop loses and gains nothing",abs(loop(b)-loop(a))<=0.002*loop(a)+200,f"{loop(a):,} to {loop(b):,} mB")
    low=[n for n,q in b.items() if q["kind"]=="M" and float(q["low"])<0.93*float(q["high"])]; ok("volts hold still",not low,", ".join(low))
def phase(s,title,do,mins,undo=(),after=3,but=(),look=None):
    print(f"\n{title}"); s.do([f"tw whole level {t(AT('CRUDE-OIL'))} tfmg:crude_oil 95"]+[f"tw whole level {t(AT(n))} {f} {60 if n in("ETHANE","DIESEL") else 10}" for n,f in WANT.items()]+list(do)); a,b,ms=run(s,"p",mins); look(a,b); dry(b,"  meanwhile ")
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
    phase(s,"no cooling: the fan stands and nobody adds water",[f"tw whole motor {t(AT('M-COOL'))} 0","setblock 8 -60 44 air"],3,[f"tw whole motor {t(AT('M-COOL'))} 256","setblock 8 -60 44 create:creative_fluid_tank","tw fluid 8 -60 44 minecraft:water 1000"],4,look=lambda a,b: ok("  the plant slows down and nothing trips",all(b[n]["trips"]=="0" for n in FLOW),f"crude {b['CRUDE']['rate']} mB per tick, {b['CRUDE']['now']}"))
    off=f"{PUMP[0]} -60 24"; phase(s,"the only pump of the pipeline stands still",[f"setblock {off} air","tick sprint 40"],5,[f"setblock {off} create:creative_motor[facing=north]{{ScrollValue:256}}"],3,look=lambda a,b: ok("  not a drop leaves the crude tank",held(b["CRUDE-OIL"])[1]==held(a["CRUDE-OIL"])[1],f"{held(a['CRUDE-OIL'])[1]:,} to {held(b['CRUDE-OIL'])[1]:,} mB"))
    p=AT("CRUDE-OIL")
    phase(s,"the crude runs out",[f"tw whole level {t(p)} tfmg:crude_oil 0"],5,[f"tw whole level {t(p)} tfmg:crude_oil 95"],3,look=lambda a,b: ok("  pipeline and terminals run empty, some 300 buckets later the tower waits","crude_oil" not in b["CRUDE"]["feed"] or float(b["CRUDE"]["share"])<100,b["CRUDE"]["now"]))
    # the control room
    x=ROOMSAID[0]; print(); print("the control room"); ok("  computer linked, program runs","program runs" in x and "NOTHING" not in x,"; ".join(re.findall(r"ready[: ].*",x))[:200])
    p=AT("ETHYLENE"); phase(s,"ethylene over 80%: the rule stops the furnace",[f"tw whole level {t(p)} tfmg:ethylene 90"],1.5,[f"tw whole level {t(p)} tfmg:ethylene 20"],3,look=lambda a,b: ok("  the furnace is held",float(b["FURNACE"]["share"])<40,b["FURNACE"]["now"]))
    # save, stop, start again
    print("\nthe server is restarted"); s.do(["tw whole say before"]); a=read(s.text(),"before"); plan=f"{S}/{NAME}.plan"; s.stop(); s=Server(keep=True); s.do([f"tw whole plan {plan}"]); time.sleep(8); s.do(["tw whole say after"]); b=read(s.text(),"after")
    d=[f"{n} {held(b[n])[1]-held(a[n])[1]:+,}" for n in a if a[n]["kind"]=="T" and abs(held(b[n])[1]-held(a[n])[1])>20000 or a[n]["kind"]=="T" and held(a[n])[0]!=held(b[n])[0]]; ok("  the tanks hold what they held",not d,", ".join(d))
    run(s,"q",2); _,b,ms=run(s,"r",1.5); running(b,"  afterwards ",80); dry(b,"  afterwards "); s.stop()
if __name__=="__main__":
    if DRY: main(); sys.exit()
    main_run(); e=[x for x in re.findall(r".*ERROR.*",open(f"{S}/run-{NAME}.log",errors="replace").read()) if "tfmgpetro" in x.lower()]; ok("no errors of ours in the log",not e,e[0][:200] if e else ""); n=RESULT.count(False); print(f"\n{len(RESULT)-n} ok, {n} wrong"); sys.exit(n>0)
