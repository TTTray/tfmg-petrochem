# after every pointer move of Skydive in the open world: pointer back to the middle, so that the same spot can be pointed at again
import os,re,subprocess,time,glob
S=os.path.expanduser("~/.cache/petro-skydive"); V=os.path.expanduser("~/.cache/petro-tw-view"); os.chdir(S)
env=dict(os.environ,DISPLAY=":77"); cur=None; f=None; log=open(V+"/run.log",errors="ignore"); n=0
def screen():
    log.seek(0,2); p=f"{V}/box/{time.time_ns()}.txt"; open(p+".x","w").write("see\n"); os.rename(p+".x",p)
    t=time.time(); b=""
    while time.time()-t<1.2:
        b+=log.read(); m=re.search(r"\[tw\] sees .*? \| screen (\S+) \|",b)
        if m: return m[1]
        time.sleep(.03)
    return "?"
while subprocess.run(["pgrep","-f","[w]alk.py"],capture_output=True).returncode==0 or n<5:
    n+=1
    try: name=open(".now").read().strip()+".jsonl"
    except OSError: name=None
    if name!=cur or f is None or (os.path.exists(name) and os.path.getsize(name)<f.tell()):
        if name and os.path.exists(name): cur=name; f=open(name,errors="ignore"); f.seek(0,2)
        else: time.sleep(.3); continue
    for _ in range(40):
        t=f.read()
        if "computer.move" in t:
            time.sleep(.25)
            if screen() in ("nothing",): 
                if "computer.move" not in f.read(): subprocess.run(["xdotool","mousemove","960","540"],env=env)
        time.sleep(.1)
