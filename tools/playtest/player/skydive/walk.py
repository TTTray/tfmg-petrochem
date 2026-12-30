# walk.py N[:step,step] ... : Skydive does the steps of stations one by one; it is put before every sign, with the things of the chests in its bar. Stops at LIMIT % used
import json,os,re,subprocess,sys,time
args=sys.argv[1:]; STAY={(7,7)}; LIMIT=int(os.environ.get("LIMIT","90")); PER=int(os.environ.get("PER","50"))
S=os.path.expanduser("~/.cache/petro-skydive"); sys.path.insert(0,S)
import steps; steps.S=S; boxes=[]
g,R=steps.load(); os.chdir(S)
def used():
    o=subprocess.run([os.path.expanduser("~/Apps/freefall/freefall-v0.27.0-linux-x86_64/freefall"),"--probe"],capture_output=True,text=True).stdout; m=re.search(r"used=(\d+)%",o); return int(m[1]) if m else 100
fly=lambda *a: subprocess.run(["bash","fly.sh",*a],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def game(*l):
    p=S+"/.o.txt"; open(p,"w").write("\n".join(l)+"\n"); subprocess.run(["bash",os.path.expanduser("~/.cache/petro-tw/studio.sh"),"say",p])
KIT=json.load(open("kits.json")); HINT=json.load(open("hints.json"))
for a in args:
    if os.path.exists('stop'): os.remove('stop'); print('stopped on request'); break
    n,_,only=a.partition(":"); n=int(n); name=f"w{n:02d}"; os.makedirs(name,exist_ok=True); todo=[q for q in R[n] if not only or str(q[0]) in only.split(",")]
    if n==1: todo=sorted(todo,key=lambda q:q[0])+[(9,52,-60,-17,0,"CLICK ME: Crude Oil and Water start. Then look at the tower with the goggles: does it run?")]
    T0=None; MAXS=int(os.environ.get("MAXS","99999"))
    u=used()
    if u>=LIMIT: print("stopped at",u,"%"); break
    out=open(name+"/report.txt","a")
    def say(*x):
        s=" ".join(map(str,x)); print(s,flush=True); out.write(s+"\n"); out.flush()
    say(f"===== {n}. {g['T'][n][0]} (used {u} %)")
    game("close","srv clear @a","srv item replace entity @a armor.head with create:goggles",*[f"srv give @a {i}" for i in ["create:wrench"]+KIT.get(str(n),[])],"nochat")
    for e in (".jsonl",".log"):
        if os.path.exists(name+e): os.remove(name+e)
    first=True; pos=0; buf=""; seen=set()
    for q in todo:
        if T0 and time.time()-T0>MAXS-45: say('out of time before step',q[0]); break
        k,x,y,z,rot,text=q; dx,dz,yaw={0:(0,2.3,180),4:(-2.3,0,-90),8:(0,-2.3,0),12:(2.3,0,90)}[rot]; d_=1.0 if n==12 and y>-60 else 1; dx,dz=(dx*0.5,dz*0.5) if n==12 and y>-60 else (dx,dz)
        game(*([] if (n,k) in STAY else ["close"]),f"srv tp @a {x+.5+dx} {y} {z+.5+dz} {yaw} 12",*([f"srv clear @a",*[f"srv give @a {i}" for i in ["create:wrench"]+KIT[f"{n}.{k}"]]] if f"{n}.{k}" in KIT else []),"w 10"); time.sleep(1.2)
        if first: fly("start",name,str(len(todo)*(PER+6)+20)); pid=int(open(".pid").read()); first=False; T0=time.time()
        t0=time.time(); fly("say",f"STEP {k}. The sign in front of you says: {text}. {HINT.get(f'{n}.{k}','')} Do it now.")
        done=False; acts=0; asked=0; told=False
        while time.time()-t0<PER and not done:
            time.sleep(.25)
            if not told and time.time()-t0>PER-22: told=True; fly("say","Time is nearly up for this step. Send your one text1 line now: OK or PROBLEM and what you see.")
            if not os.path.exists(name+".jsonl"): continue
            with open(name+".jsonl",errors="ignore") as f: f.seek(pos); buf+=f.read(); pos=f.tell()
            *L,buf=buf.split("\n")
            for l in L:
                if '"computer.commands"' not in l: continue
                for w in json.loads(l)["event"].get("updates",[]):
                    c=w.get("command") or {}
                    if w["op"]!="ready" or w["command_id"] in seen: continue
                    seen.add(w["command_id"]); acts+=1
                    if c["type"].endswith("label") and time.time()-t0>3:
                        say(f"[{k}] {time.time()-t0:3.0f}s {acts} acts: {c['text']}")
                        if c["text"].upper().startswith("QUESTION") and asked<2:
                            asked+=1; subprocess.run(["bash","pic.sh",f"{name}/q{k}_{asked}","960"])
                            if os.path.exists("answer"): os.remove("answer")
                            print(f"ASKS {S}/{name}/q{k}_{asked}.jpg | sign: {text} | {c['text']}",flush=True); w0=time.time()
                            while time.time()-w0<45 and not os.path.exists("answer"): time.sleep(.3)
                            fly("say",open("answer").read().strip() if os.path.exists("answer") else "Nobody can answer now. Try what seems best to you, then report."); t0=time.time()
                        else: done=True
        if not done: say(f"[{k}] no answer in {PER} s, {acts} acts")
        subprocess.run(["bash","pic.sh",f"{name}/{k}","960"]); os.remove(f"{name}/{k}.png")
        try: os.kill(pid,0)
        except OSError: say("session ended by itself"); break
    if os.environ.get("OPINION") and not first:
        fly("say","That was the last step. Now tell your honest opinion as a player in two or three text1 lines, each at most 25 words: what was fun or looked good, what was confusing or annoying, and what you would change first."); t0=time.time(); last=t0; got=0
        while time.time()-t0<30 and not (got and time.time()-last>7):
            time.sleep(.3)
            with open(name+".jsonl",errors="ignore") as f: f.seek(pos); buf+=f.read(); pos=f.tell()
            *L,buf=buf.split("\n")
            for l in L:
                if '"computer.commands"' not in l: continue
                for w in json.loads(l)["event"].get("updates",[]):
                    c=w.get("command") or {}
                    if w["op"]=="ready" and w["command_id"] not in seen and c["type"].endswith("label"): seen.add(w["command_id"]); got+=1; last=time.time(); say("THINKS:",c["text"])
    fly("stop")
print("ALL DONE, used",used(),"%")
