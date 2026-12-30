# all step signs of the guided world: station -> [(step, x, z, rot, text)]
import os,sys,io,contextlib,json
def load():
    os.chdir(os.path.expanduser("~/.cache/petro-tw")); sys.argv=["guide.py"]; L=[]
    src=open("guide.py").read().replace("HERE,HIT=","_s=step\ndef step(n,x,z,text,rot=0,y=Y,at=None): STEPS.append((n,x,y,z,rot,text)); _s(n,x,z,text,rot,y,at)\nHERE,HIT=",1)
    g={"__name__":"g","STEPS":L}
    with contextlib.redirect_stdout(io.StringIO()): exec(src,g)
    r={}
    for s in range(1,20):
        x0=g["SX"](s)
        r[s]=[]
    X=sorted((g["SX"](s),s) for s in range(1,20))
    for n,x,y,z,rot,t in L:
        s=[q for a,q in X if a-1<=x][-1]; r[s].append((n,x,y,z,rot,t))
    return g,r
if __name__=="__main__":
    g,r=load()
    for s in r: print(s,g["T"][s][0]); [print("   ",*q) for q in r[s]]
