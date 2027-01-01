"""
Models and texture of everything 0.8 is made of: pump, pipe, terminal. Plain Python with numpy, no Blender needed.

  python3 tools/plant_models.py [--sheet]        writes art/plant/*.obj, *.mtl and plant.png; gen_data.py copies them into the assets

Parts are lofts and boxes in pixels (16 a block). Pipe parts are measured from the middle of the block, the pump from the
middle of its core block except for the height, which starts at the ground. Shaft along x, flow towards +z (south).
The material "paint" is grey-white and takes the dye colour in game; everything else keeps its own.
"""
import math, sys, zlib
import numpy as np
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "art/plant"; OUT.mkdir(parents=True, exist_ok=True)


class V(np.ndarray):
    def __new__(cls, a): return np.array([float(x) for x in a]).view(cls)
    x, y, z = (property(lambda s, i=i: float(s[i])) for i in range(3))
    @property
    def length(s): return float(np.linalg.norm(s))
    def cross(s, o): return np.cross(s, o).view(V)


class M:
    @staticmethod
    def Rotation(a, _, axis):
        c, s = math.cos(a), math.sin(a)
        return np.array({"X": ((1, 0, 0), (0, c, -s), (0, s, c)), "Y": ((c, 0, s), (0, 1, 0), (-s, 0, c)), "Z": ((c, -s, 0), (s, c, 0), (0, 0, 1))}[axis], float)


hx=lambda s:np.array([int(s[i:i+2],16) for i in(0,2,4)],float)
RAMP={k:[hx(c) for c in v.split()] for k,v in dict(
 steel="1d2023 30363b 4b5256 5f666b 777d81 8f9598", iron="17181b 232429 303238 3f4148 52545c 6b6e76",
 copper="5e2f26 8b4634 ae5d44 c97555 de9070 f2b596", brass="5a3a1c 8d5f2a b98439 d9a94e f1cf74 ffeeb0",
 andesite="42473f 5c6259 767c71 8f968a a8aea1 c6cbbe", wood="2e1f11 3f2b18 523a21 66492b 7b5a37 8d6a44",
 red="4a1212 701a18 952421 b93029 d64a3b ee7a62", dark="08090a 0d0e10 121316 1a1b1f 24262a 303236").items()}
RAMP["blue"]=[tuple(int(h[i:i+2],16) for i in (0,2,4)) for h in "122c5c 1a3e7a 265496 3a70b2 5c94ce 96c2e8".split()]
IM={}
def tex(mat,style,w,h):
    k=f"{mat}_{style}_{w}x{h}"
    if k in IM: return k
    r=RAMP[mat]; g=np.full((h,w),2); a=np.full((h,w),255); rng=np.random.default_rng(zlib.crc32(k.encode())); c=None
    if style in("frame","bolt","hole","glass"):
        # Create's casing look: a lit edge, a dark groove, a sheen across the panel
        for y in range(h):
            for x in range(w):
                s=(x+y)%9; g[y,x]=3 if s in(2,3) and min(w,h)>6 else 2
                if rng.random()<.07: g[y,x]-=1
                e=min(x,y,w-1-x,h-1-y)
                if e==0: g[y,x]=5 if y==0 else 4 if x==0 else 3
                if e==0 and rng.random()<.2: g[y,x]-=1
                if e==1 and min(w,h)>6: g[y,x]=1 if (y==1 or x==1) else 2
        if min(w,h)<=3: g[:]=3; g[0]=4; g[-1]=2
        if style=="bolt" and min(w,h)>=8:
            for x in(2,w-3):
                for y in(2,h-3): g[y,x]=5; 
    if style in("ph","pv"):
        L,T=(w,h) if style=="ph" else (h,w)
        prof=[1 if t in(0,T-1) else 4 if t==max(1,T//4) else 3 if t<T//2 else 2 for t in range(T)]
        q=np.array(prof)[:,None].repeat(L,1)
        for _ in range(L*T//110):
            t=rng.integers(1,max(2,T-1));l=rng.integers(0,L);q[t,l:l+rng.integers(2,6)]-=1
        g=q if style=="ph" else q.T
    if style=="flat": g[:]=4
    if style=="worn":   # painted or bare metal that has seen weather: a lit upper edge, scuffs, a few chips down to the primer
        g[:]=4; m=rng.random((h,w)); g[m<.22]=3; g[m>.93]=5; g[m<.045]=2
        if h>=3: g[-1]=np.minimum(g[-1],3); g[-1,m[-1]<.3]=2
        if w>=3 and h>w: g[:,-1]=np.minimum(g[:,-1],3)
        if min(w,h)>=6: g[1,1]=g[1,-2]=g[-2,1]=g[-2,-2]=1
    if style=="grate":  # walkway: bars with the dark showing through
        for y in range(h):
            for x in range(w): g[y,x]=5 if y%4==0 else 3 if x%3==0 else 0
    if style=="plank":
        for y in range(h):
            for x in range(w): g[y,x]=1 if x%4==3 else 3 if rng.random()<.25 else 2
    c=np.array(r)[np.clip(g,0,5)]
    if style=="hole": m=3; c[m:h-m,m:w-m]=RAMP["dark"][1]
    if style=="glass":
        m=2
        for y in range(m,h-m):
            for x in range(m,w-m):
                e=min(x-m,y-m,w-1-m-x,h-1-m-y); a[y,x]=255 if e==0 else 0; c[y,x]=hx("a9dbe0") if (x+y)%7<3 else hx("7fbccb")
    if style=="casing":
        c=np.array(RAMP["wood"])[np.array([[1 if x%4==0 else 3 if (x*7+y)%5==0 else 2 for x in range(w)] for y in range(h)])]
        for y in range(h):
            for x in range(w):
                e=min(x,y,w-1-x,h-1-y)
                if e<2: c[y,x]=r[(5 if y==0 else 4 if x==0 else 3) if e==0 else 2]
                elif e==2 : c[y,x]=RAMP["wood"][0]
    if style=="trim":
        s0=np.array(RAMP["steel"])
        for y in range(h):
            for x in range(w):
                e=min(x,y,w-1-x,h-1-y)
                c[y,x]=r[5 if y==0 else 4 if x==0 else 3] if e==0 else r[2] if e==1 else s0[1] if e==2 else s0[3 if (x+y)%9 in(2,3) else 2]
                if e==4 and x in(4,w-5) and y in(4,h-5): c[y,x]=s0[5]
    if style=="dial":
        for y in range(h):
            for x in range(w):
                e=min(x,y,w-1-x,h-1-y)
                c[y,x]=r[4] if e==0 else hx("efe6cf")
                if e==1 and y<h/2 and x>w/2: c[y,x]=hx("c0392b")
        for i in range(h//2): c[h//2-i+1 if h//2-i+1<h else h-1,w//2+(i//2)]=hx("30302f")
    if style=="oil": c[:]=hx("1a120c"); c[::3,1::5]=hx("3a2816")
    IM[k]=np.dstack([c,a]); return k
RAMP["paint"]=[np.full(3,v) for v in (98.,155.,214.,234.,245.,255.)]
RAMP["amber"]=[hx(c) for c in "5a2a08 8d470d c56f14 f09a2a ffc35c ffe6a6".split()]
RAMP["yellow"]=[hx(c) for c in "5b4511 8f6d1c c7982a d8a52a e2b957 ebcf8c".split()]
RAMP["white"]=[hx(c) for c in "545758 858989 b9bfc0 c9cfd0 d5dadb e2e6e6".split()]
RAMP["green"]=[hx(c) for c in "0f3d1c 17602b 22913f 35c35a 6be388 b6f7c4".split()]
RAMP["lcd"]=[hx("10181e")]*6
RAMP["blue"]=[hx(c) for c in "0b1730 132650 1b3a78 24509c 3f74c4 86aee6".split()]
RAMP["stud"]=[hx(c) for c in "3a4045 5d6469 7d858a 9ca3a7 b4babd ccd1d3".split()]
RAMP["paint_b"]=[np.full(3,v) for v in (130.,166.,196.,212.,230.,246.)]
RAMP["plain"]=[hx(c) for c in "272c30 3f464b 5f666b 70777b 888f92 a4aaac".split()]
RAMP["worn"]=[hx(c) for c in "26282a 383b3d 494d50 5b6063 6c7174 7c8183".split()]
RAMP["oldbrass"]=[hx(c) for c in "3a2712 573c1d 755429 8f6a35 a57f43 b8935a".split()]
RAMP["rim"]=RAMP["plain"] # flanges: always drawn with TFMG's steel, see steeled()
RAMP["ring"]=[np.full(3,v) for v in (120.,160.,196.,222.,244.,255.)]
RAMP["glassy"]=[hx(c) for c in "4c8ea0 6fb0c0 8fcbd8 a9dbe0 c4ebee e4f8fa".split()]
Q={"north":lambda a,b:[(b[0],b[1],a[2]),(a[0],b[1],a[2]),(a[0],a[1],a[2]),(b[0],a[1],a[2])],
 "south":lambda a,b:[(a[0],b[1],b[2]),(b[0],b[1],b[2]),(b[0],a[1],b[2]),(a[0],a[1],b[2])],
 "east":lambda a,b:[(b[0],b[1],b[2]),(b[0],b[1],a[2]),(b[0],a[1],a[2]),(b[0],a[1],b[2])],
 "west":lambda a,b:[(a[0],b[1],a[2]),(a[0],b[1],b[2]),(a[0],a[1],b[2]),(a[0],a[1],a[2])],
 "up":lambda a,b:[(a[0],b[1],a[2]),(b[0],b[1],a[2]),(b[0],b[1],b[2]),(a[0],b[1],b[2])],
 "down":lambda a,b:[(a[0],a[1],b[2]),(b[0],a[1],b[2]),(b[0],a[1],a[2]),(a[0],a[1],a[2])]}
AX={"north":2,"south":2,"east":0,"west":0,"up":1,"down":1}
def orient(pts,uv,out):
    n=V((0,0,0))
    for i in range(1,len(pts)-1): n=n+(pts[i]-pts[0]).cross(pts[i+1]-pts[0])
    return (pts,uv) if float(np.dot(n,out))>=0 else (pts[::-1],uv[::-1])
class Part:
    """Faces are (texture, corners, uv). Nothing is drawn from behind in game, so every face has to know which way is out"""
    def __init__(s): s.f=[]; s.marks=[]
    def at(s,name=""):
        """what comes from here on is a part of the machine that is placed by itself; "" the frame it stands on"""
        s.marks=s.marks+[(len(s.f),name)]
    def piece(s,name):
        p=Part(); m=[(0,"")]+s.marks+[(len(s.f),"")]; p.f=[x for (a,n),(b,_) in zip(m,m[1:]) if n==name for x in s.f[a:b]]; return p
    def poly(s,t,pts,uv,out=None):
        pts=[V(p) for p in pts]
        if out is not None: s.f.append((t,*orient(pts,uv,V(out))))
        else: s.f+=[(t,pts,uv),(t,pts[::-1],uv[::-1])]
    def box(s,a,b,mat,style="frame",axis=None,rot=None,skip=(),**over):
        """a,b in pixels. axis: a pipe running that way. rot=(axis,deg,origin)"""
        d=[b[i]-a[i] for i in range(3)]
        C0=(V(a)+V(b))/2
        if rot: C0=M.Rotation(math.radians(rot[1]),3,"XYZ"[rot[0]])@(C0-V(rot[2]))+V(rot[2])
        for n,q in Q.items():
            if n in skip: continue
            k=AX[n]; w,h={0:(d[2],d[1]),1:(d[0],d[2]),2:(d[0],d[1])}[k]
            mt,st=over.get(n,(mat,style))
            if axis is not None and n not in over:
                if k==axis: st="frame"
                else: st="ph" if {0:2,1:0,2:0}[k]==axis else "pv"
            pts=[V(p) for p in q(a,b)]
            if rot:
                o=V(rot[2]); R=M.Rotation(math.radians(rot[1]),3,"XYZ"[rot[0]]); pts=[R@(p-o)+o for p in pts]
            mid_=sum(pts,V((0,0,0)))/4; s.poly(tex(mt,st,max(1,round(w)),max(1,round(h))),pts,[(0,1),(1,1),(1,0),(0,0)],mid_-C0)
        return s
    def add(s,o,move=(0,0,0),R=None):
        for t,p,u in o.f: s.f.append((t,[(R@q if R is not None else q)+V(move) for q in p],u))
        return s
RX,RY,RZ=(lambda d:M.Rotation(math.radians(d),3,"X")),(lambda d:M.Rotation(math.radians(d),3,"Y")),(lambda d:M.Rotation(math.radians(d),3,"Z"))
def skin(mat,w,h,style):
    if style!="skin": return tex(mat,style,w,h)
    k=f"{mat}_skin_{w}x{h}"
    if k not in IM:
        rng=np.random.default_rng(zlib.crc32(k.encode())); g=np.full((h,w),2); g[:,0]=3
        if w>3: g[:,-1]=1
        for _ in range(max(1,w*h//45)): y=rng.integers(0,h); g[y:y+rng.integers(2,5),rng.integers(0,w)]+=rng.choice((-1,1))
        if h<=3: g[:]=3; g[0]=4; g[-1]=2
        IM[k]=np.dstack([np.array(RAMP[mat])[np.clip(g,0,5)],np.full((h,w),255)])
    return k
MAP={"x":lambda a,b,t:V((t,b,a)),"y":lambda a,b,t:V((a,t,b)),"z":lambda a,b,t:V((a,b,t))}
def wheel(p,c,r=6,mat="red"):
    k=r*.4142
    for i in range(8): p.box((c[0]-k+.25*(i%2),c[1]-.8+.06*(i%2),c[2]+r-1.6),(c[0]+k-.25*(i%2),c[1]+.8-.06*(i%2),c[2]+r),mat,"flat",rot=(1,45*i,c))
    for a in(0,90): p.box((c[0]-.7,c[1]-.5,c[2]-r+1),(c[0]+.7,c[1]+.5,c[2]+r-1),mat,"flat",rot=(1,a,c))
    p.box((c[0]-1.3,c[1]-1,c[2]-1.3),(c[0]+1.3,c[1]+1.2,c[2]+1.3),"iron")
def boltrow(p,xs,zs,y0,y1):
    for x in xs:
        for z in zs: p.box((x-.9,y0,z-.9),(x+.9,y1,z+.9),"steel","flat")
def ng(n,r,c=(0,0),rx=1,ry=1):
    k=r/math.cos(math.pi/n); return [(c[0]+rx*k*math.cos(math.tau*(i+.5)/n),c[1]+ry*k*math.sin(math.tau*(i+.5)/n)) for i in range(n)]
_sk=skin
def skin(mat,w,h,style):
    if style[0]=="l" and style[1:].isdigit():
        k=f"{mat}_{style}"; IM.setdefault(k,np.dstack([RAMP[mat][int(style[1:])].reshape(1,1,3),np.full((1,1),255)])); return k
    if style=="coat":   # painted plate: calm, a few long strokes, no dark seam along the edges
        k=f"{mat}_coat_{w}x{h}"
        if k not in IM:
            rng=np.random.default_rng(zlib.crc32(k.encode())); a=np.array(RAMP[mat]); c=np.tile((a[2]+a[3])/2,(h,w,1))
            for _ in range(max(1,w*h//50)):
                y=rng.integers(0,h); x=rng.integers(0,w); c[y:y+rng.integers(3,8),x]=a[2] if rng.random()<.6 else a[3]
            IM[k]=np.dstack([c,np.full((h,w),255)])
        return k
    if style=="pane":
        k=f"pane_{w}x{h}"
        if k not in IM:
            c=np.zeros((h,w,4))
            for y in range(h):
                for x in range(w):
                    if min(y,h-1-y)==0: c[y,x]=(*RAMP["glassy"][2 if (x+y)%5 else 4],255)
            IM[k]=c
        return k
    return _sk(mat,w,h,style)
def mid(q): return (sum(a for a,_ in q)/len(q),sum(b for _,b in q)/len(q))
def inset(q,d):
    c=mid(q); return [(c[0]+(a-c[0])*(1-d/max(.1,math.dist((a,b),c))),c[1]+(b-c[1])*(1-d/max(.1,math.dist((a,b),c)))) for a,b in q]
def quad(p,t,pts,out=None): p.poly(t,pts,[(0,1),(1,1),(1,0),(0,0)],out)
def face(p,q,axis,t,mat,sign,open_=False):
    """an end plate: a lit rim, a dark groove, a plain field"""
    f=MAP[axis]; n=len(q); r=[q,inset(q,.9),inset(q,1.7)]; o=f(0,0,sign)
    for j,l in((0,4),(1,1)):
        for i in range(n): quad(p,skin(mat,1,1,f"l{l}"),[f(*r[j][i],t),f(*r[j][(i+1)%n],t),f(*r[j+1][(i+1)%n],t),f(*r[j+1][i],t)],o)
    if not open_: p.poly(skin(mat,1,1,"l2"),[f(*a,t) for a in r[2]],[(.5,.5)]*n,o)
def loft(p,qa,ta,qb,tb,axis,mat="plain",style="coat",faces={},ends=True,inside=None):
    """inside: texture material of the inner wall, for what you can look into"""
    f=MAP[axis]; n=len(qa); L=max(1,round(math.dist((*qa[0],ta),(*qb[0],tb)))); ca,cb=mid(qa),mid(qb); C=(f(*ca,ta)+f(*cb,tb))/2
    for i in range(n):
        m,s=faces.get(i,(mat,style))
        if m is None: continue
        a,b=qa[i],qa[(i+1)%n]; c,d=qb[i],qb[(i+1)%n]; w=max(1,round(max(math.dist(a,b),math.dist(c,d))))
        pts=[f(*a,ta),f(*b,ta),f(*d,tb),f(*c,tb)]; out=sum(pts,V((0,0,0)))/4-C
        if abs(ta-tb)<1e-6: out=None
        quad(p,skin(m,w,L,s),pts,out)
        if inside and out is not None: quad(p,skin(m if s in("pane","pw") else inside,w,L,s),pts,-out)
    if ends: s=1 if ta>tb else -1; face(p,qa,axis,ta,mat,s); face(p,qb,axis,tb,mat,-s)
    return p
def ring(p,axis,a,b,ri,ro,mat="iron",c=(0,0),n=12):
    qo,qi=ng(n,ro,c),ng(n,ri,c); loft(p,qo,a,qo,b,axis,mat,ends=False); f=MAP[axis]; lo,hi=min(a,b),max(a,b)
    for t,s in((lo,-1),(hi,1)):
        for i in range(n): quad(p,skin(mat,1,1,"l4" if s>0 else "l3"),[f(*qo[i],t),f(*qo[(i+1)%n],t),f(*qi[(i+1)%n],t),f(*qi[i],t)],f(0,0,s))
def cyl(p,axis,a,b,r,c=(0,0),mat="plain",n=12,style="coat",ends=True,faces={}): q=ng(n,r,c); return loft(p,q,a,q,b,axis,mat,style,faces,ends)
def hexa(p,axis,a,b,x,y,r,turn=0,mat="stud",caps=(True,True)):
    """a hexagon bar between a and b; r is half its width across the flats"""
    f=MAP[axis]; k=r/math.cos(math.pi/6); q=[(x+k*math.cos(turn+math.tau*i/6),y+k*math.sin(turn+math.tau*i/6)) for i in range(6)]; a,b=min(a,b),max(a,b); c=f(x,y,(a+b)/2)
    for i in range(6):
        pts=[f(*q[i],a),f(*q[(i+1)%6],a),f(*q[(i+1)%6],b),f(*q[i],b)]; quad(p,skin(mat,1,1,"l%d"%(4,2,3,4,2,3)[i]),pts,sum(pts,V((0,0,0)))/4-c)
    for t,s,on in((a,-1,caps[0]),(b,1,caps[1])):
        if on: p.poly(skin(mat,1,1,"l5"),[f(*z,t) for z in q],[(.5,.5)]*6,f(0,0,s))
def bolts(p,axis,a,b,r,c=(0,0),n=8,s=.75,mat="iron"):
    for i in range(n):
        t=math.tau*(i+.5)/n; hexa(p,axis,a,b,c[0]+r*math.cos(t),c[1]+r*math.sin(t),s*1.15,t)
def fl(p,axis,a,b,r,c=(0,0),n=12,k=8,mat="rim"): cyl(p,axis,a,b,r,c,mat,n,"coat"); bolts(p,axis,min(a,b)-.6,max(a,b)+.6,r-1.1,c,k)
PIPE=6.0
def nsupport():
    p=Part().box((-7.5,-8,-3.2),(7.5,-6.6,3.2),"andesite","frame")
    for s in(-1,1): p.box((s*5-1.4,-6.6,-1.8),(s*5+1.4,-2.6,1.8),"iron")
    return p
def elbow(col,arms):
    """round elbow between two directions, e.g. ((1,0,0),(0,0,1)); swept in 4 steps"""
    p=Part(); d1,d2=V(arms[0]),V(arms[1]); O=(d1+d2)*8; N=d1.cross(d2); q=ng(12,PIPE); S=5
    def ring_(t):
        a=math.pi/2*t; r=-d2*math.cos(a)-d1*math.sin(a) # from the corner centre outwards
        return [O+r*(8+x)+N*y for x,y in q]
    for i in range(S):
        A2,B2=ring_(i/S),ring_((i+1)/S)
        c=(sum(A2,V((0,0,0)))+sum(B2,V((0,0,0))))/24
        for k in range(12):
            q4=[V(z) for z in(A2[k],A2[(k+1)%12],B2[(k+1)%12],B2[k])]; o=sum(q4,V((0,0,0)))/4-c; quad(p,skin(col,3,3,"coat"),q4,o); quad(p,skin("iron",3,3,"coat"),q4,-o)
    return p
PH,PC=5.25,2.2
def ch(h=PH,c=PC): return [(h-c,h),(-(h-c),h),(-h,h-c),(-h,-(h-c)),(-(h-c),-h),(h-c,-h),(h,-(h-c)),(h,h-c)] # side i is a flat for even i, a corner for odd i
_sp=skin
def skin(mat,w,h,style):
    """pf/pc: flat and corner of a pipe. Create's way of shading: one soft shine along the middle, darker towards the corners. b: with a dark line at both ends"""
    if style=="pw":   # a pane: lit glass edge all round, clear inside
        k=f"pane_w_{w}x{h}"
        if k not in IM:
            c=np.zeros((h,w,4))
            for y in range(h):
                for x in range(w):
                    if min(x,w-1-x,y,h-1-y)==0: c[y,x]=(*RAMP["glassy"][5 if x==0 and y%7<5 else 4 if x==0 or y==0 else 2 if y%5 else 1],255)
            IM[k]=c
        return k
    if style not in("pf","pc","pfb","pcb"): return _sp(mat,w,h,style)
    k=f"{mat}_{style}_{w}x{h}"
    if k not in IM:
        rng=np.random.default_rng(zlib.crc32(k.encode())); flat=style[1]=="f"
        row=[3+min(2,min(x,w-1-x)) for x in range(w)] if flat else [2]*w
        g=np.tile(np.array(row),(h,1))
        if h>4:
            for _ in range(max(1,w*h//26)):
                x=rng.integers(1,w-1) if flat else rng.integers(0,w); y=rng.integers(0,h); g[(y+np.arange(rng.integers(3,8)))%h,x]=row[x]-1 if flat else 2
        if style[-1]=="b": g[0]-=2; g[-1]-=2
        IM[k]=np.dstack([np.array(RAMP[mat])[np.clip(g,0,5)],np.full((h,w),255)])
    return k
PF={i:("pf" if i%2==0 else "pc") for i in range(8)}
# The steel itself is TFMG's own pipe texture, used where it lies in that mod (a required one); no picture of it is in this project.
def tf(x,y,w,h,sheet="steel_pipes"):
    k=f"tfmg!{sheet}!{x}!{y}!{w}!{h}"; EXT.setdefault(k,(sheet,x,y,w,h)); return k
EXT={}
def tq(p,t,pts,out,turn=False): p.poly(t,pts,[(0,0),(0,1),(1,1),(1,0)] if turn else [(0,1),(1,1),(1,0),(0,0)],out)
def steel_side(p,k,A,B,o,v0,v1):
    """one side of the pipe between the edges A and B, texture rows v0..v1 of 16: a flat takes the middle of TFMG's pipe, a corner the soft edge of it"""
    if k%2==0: tq(p,tf(1,v0,6,v1-v0),[A[0],A[1],B[1],B[0]],o)
    else:
        a,b=(A[0]+A[1])/2,(B[0]+B[1])/2; tq(p,tf(6,v0,1,v1-v0),[A[0],a,b,B[0]],o); tq(p,tf(1,v0,1,v1-v0),[a,A[1],B[1],b],o)
def body(p,z0,z1,h=PH,c=PC,inside=True,skip=()):
    q=ch(h,c)
    for i in range(8):
        if i in skip: continue
        a,b=q[i],q[(i+1)%8]; A,B=[V((*a,z0)),V((*b,z0))],[V((*a,z1)),V((*b,z1))]; o=V((a[0]+b[0],a[1]+b[1],0))
        steel_side(p,i,A,B,o,z0+8,z1+8)
        if inside: quad(p,skin("iron",6,16,"coat"),[*A,*B[::-1]],-o)
    return p
def edge8(p,z0,z1,h,c,t=(19,2)):
    """the edge of a plate: TFMG's rim, lit side towards +z"""
    q=ch(h,c)
    for i in range(8):
        a,b=q[i],q[(i+1)%8]; tq(p,tf(t[0],22 if i%2==0 else 25,t[1],10 if i%2==0 else 4),[V((*a,z0)),V((*a,z1)),V((*b,z1)),V((*b,z0))],V((a[0]+b[0],a[1]+b[1],0)))
def ring8(p,t,s,qo,qi,tex_):
    for i in range(8): p.poly(tex_,[V((*qo[i],t)),V((*qo[(i+1)%8],t)),V((*qi[(i+1)%8],t)),V((*qi[i],t))],[(0,1),(1,1),(1,0),(0,0)],(0,0,s))
def lip8(p,t,s,qo,qi,mat,l="l3"): ring8(p,t,s,qo,qi,skin(mat,1,1,l))
def collar(p,z0,z1,h,c,mat,b="",lo="l1"):
    q=ch(h,c); loft(p,q,z0,q,z1,"z",faces={i:(mat,PF[i]+b) for i in range(8)},ends=False)
    for t,s in((z0,-1),(z1,1)): lip8(p,t,s,ch(h,c),ch(5,2.1),mat,lo)
    return p
def line_flange(p,o,s,nuts=False,blind=False):
    """half a bolted joint whose sealing face lies at z=o and whose back points to s: seal, plate, and hexagon heads or nuts"""
    H,K=7.85,3.0; at=lambda d:o+s*d; r=lambda a,b:sorted((at(a),at(b)))
    edge8(p,*r(0,.45),7.3,2.85,(18,1)); edge8(p,*r(.45,2.3),H,K)
    A,B,D=ch(H,K),ch(H-1,K-.42),ch(5,2.1); lit,field=tf(22,22,10,1),tf(4,27,6,2)
    ring8(p,at(.45),-s,A,ch(7.2,2.8),field); ring8(p,at(2.3),s,A,B,lit); ring8(p,at(2.3),s,B,D,field)
    if blind:  # shut, and shut to look at from inside too
        p.poly(tf(2,22,10,10),[V((*a,at(.5))) for a in ch(5.4,2.25)],[(.5+a[0]/14.6,.5+a[1]/14.6) for a in ch(5.4,2.25)],(0,0,s))
        q=ch(7.3,2.85); p.poly(tf(2,22,10,10),[V((*a,o)) for a in q],[(.5+a[0]/14.6,.5+a[1]/14.6) for a in q],(0,0,-s))
    e=(s<0,s>0)
    for x,y in((3.5,6.42),(-3.5,6.42),(6.42,3.5),(6.42,-3.5),(3.5,-6.42),(-3.5,-6.42),(-6.42,3.5),(-6.42,-3.5)):
        t=0 if abs(y)>abs(x) else math.pi/2
        if nuts: hexa(p,"z",at(2.3),at(3.2),x,y,1.15,t,caps=e); hexa(p,"z",at(3.2),at(4.1),x,y,.6,t,"iron",e)
        else: hexa(p,"z",at(2.3),at(3.7),x,y,1.15,t,caps=e)
    return p
def band8(p,z0=-3,z1=3):
    return collar(p,z0,z1,5.5,2.3,"paint_b","b")
def line_sweep(p,arms,h,c,t0,t1,S,mat=None,b=""):
    """the pipe's section bent round the corner between two directions; without a material it is the pipe itself, else a band on it"""
    d1,d2=V(arms[0]),V(arms[1]); O=(d1+d2)*8; N=d1.cross(d2)
    def at(t,q):
        a=math.pi/2*t; u=-d2*math.cos(a)-d1*math.sin(a); return [O+u*(8+x)+N*y for x,y in q]
    T=[t0+(t1-t0)*i/S for i in range(S+1)]; Q=ch(h,c)
    for i in range(S):
        A,B=at(T[i],Q),at(T[i+1],Q); m=(sum(A,V((0,0,0)))+sum(B,V((0,0,0))))/16
        for k in range(8):
            n=(k+1)%8; q=[V(z) for z in(A[k],A[n],B[n],B[k])]; o=sum(q,V((0,0,0)))/4-m
            if mat: quad(p,skin(mat,max(2,round(math.dist(Q[k],Q[n]))),5 if b else 3,PF[k]+b),q,o)
            else: steel_side(p,k,[V(A[k]),V(A[n])],[V(B[k]),V(B[n])],o,i*16/S,(i+1)*16/S); quad(p,skin("iron",3,3,"coat"),q,-o)
    if mat:
        for t,e in((t0,.05),(t1,-.05)):
            A,B=at(t,Q),at(t,ch(5,2.1)); o=A[0]-at(t+e,Q)[0]
            for k in range(8): quad(p,skin(mat,1,1,"l1"),[V(z) for z in(A[k],A[(k+1)%8],B[(k+1)%8],B[k])],o)
    return p
GIRDER,CAST,IRONB,HAZ,HUB="create:girder_pole_side","cast_iron_block","create:industrial_iron_block","caution_block/amber","create:piston_bottom"
def strip(p,sheet,a,b,c,d,out,w,L,mid_=8,y0=0,rows=16):
    """a face a-b wide and a-d long, with the texture running along it at its own size"""
    w=max(1,min(16,round(w))); x=int(max(0,min(16-w,mid_-w/2))); n=max(1,math.ceil(L/rows-.05))
    for i in range(n):
        g,h=i*rows/L,min(1,(i+1)*rows/L); tall=max(1,min(rows,round((h-g)*L))); tq(p,tf(x,y0,w,tall,sheet),[a+(d-a)*g,b+(c-b)*g,b+(c-b)*h,a+(d-a)*h],out)
def beam(p,a,b,sheet,axis=0,mid_=8,cap=CAST,skip=()):
    """a box whose sides carry a texture that runs along `axis`"""
    o=[i for i in range(3) if i!=axis]
    for k,other in((o[0],o[1]),(o[1],o[0])):
        for s in(0,1):
            if (k,s) in skip: continue
            def P(u,v): q=[0,0,0]; q[k]=(a,b)[s][k]; q[other]=(a,b)[u][other]; q[axis]=(a,b)[v][axis]; return V(q)
            n=[0,0,0]; n[k]=s*2-1; strip(p,sheet,P(0,0),P(1,0),P(1,1),P(0,1),V(n),b[other]-a[other],b[axis]-a[axis],mid_)
    for s in(0,1):
        if (axis,s) in skip: continue
        def P(u,v): q=[0,0,0]; q[axis]=(a,b)[s][axis]; q[o[0]]=(a,b)[u][o[0]]; q[o[1]]=(a,b)[v][o[1]]; return V(q)
        n=[0,0,0]; n[axis]=s*2-1; strip(p,cap,P(0,0),P(1,0),P(1,1),P(0,1),V(n),b[o[0]]-a[o[0]],b[o[1]]-a[o[1]])
    return p
def hub(p,axis,a,b,r,c=(0,0),n=8,sheet=HUB,crop=(2,2,12,12)):
    """a round joint: steel edge, a machined face at both ends"""
    cyl(p,axis,a,b,r,c,"rim",n,ends=False); f=MAP[axis]; q=ng(n,r,c); m=max(max(abs(x-c[0]),abs(y-c[1])) for x,y in q)
    for t,s in((min(a,b),-1),(max(a,b),1)): p.poly(tf(*crop,sheet),[f(*z,t) for z in q],[(.5+(x-c[0])/2/m,.5+(y-c[1])/2/m) for x,y in q],f(0,0,s))
    return p
def oiler(p,x,y,z,s=1):
    p.box((x-.6*s,y,z-.6*s),(x+.6*s,y+1.6*s,z+.6*s),"brass","flat"); q=lambda r:ng(8,r*s,(x,z))
    loft(p,q(1.7),y+1.6*s,q(1.7),y+2.6*s,"y","brass"); loft(p,q(1.45),y+2.6*s,q(1.45),y+5.2*s,"y","amber"); loft(p,q(1.8),y+5.2*s,q(1.3),y+6.4*s,"y","brass")
def tube(p,pts,r=.7,mat="copper"):
    for j,(a,b2) in enumerate(zip(pts,pts[1:])):
        r-=.05
        lo=[min(u,v)-r for u,v in zip(a,b2)]; hi=[max(u,v)+r for u,v in zip(a,b2)]; p.box(tuple(lo),tuple(hi),mat,"flat")
def ndial(p,c,axis="z",r=3.5,stem=None):
    m=dict(z=(c[0],c[1]),x=(c[2],c[1]))[axis]; t=dict(z=c[2],x=c[0])[axis]; cyl(p,axis,t-1.1,t+1.1,r,m,"brass",12)
    for s in(-1,1):
        q=ng(12,r-.9,m); f=MAP[axis]; T=t+s*1.18; p.poly(skin("white",1,1,"l5"),[f(*a,T) for a in q],[(.5,.5)]*12,f(0,0,s)); T=t+s*1.24
        for i in(0,1,2): b2=ng(12,r-1.7,m); quad(p,skin("red",1,1,"l3"),[f(*q[i],T),f(*q[(i+1)%12],T),f(*b2[(i+1)%12],T),f(*b2[i],T)],f(0,0,s))
        T=t+s*1.3; a=math.radians(65); u,v=math.cos(a),math.sin(a); quad(p,skin("iron",1,1,"l0"),[f(m[0]-u*.8-v*.35,m[1]-v*.8+u*.35,T),f(m[0]-u*.8+v*.35,m[1]-v*.8-u*.35,T),f(m[0]+u*(r-1.5),m[1]+v*(r-1.5),T),f(m[0]+u*(r-1.5)-v*.1,m[1]+v*(r-1.5),T)],f(0,0,s))
    if stem is not None: p.box((c[0]-.7,stem,c[2]-.7),(c[0]+.7,c[1]-r+.3,c[2]+.7),"brass","flat")
def bigarrow(p,y,z,x=0,s=1.0):
    p.box((x-1*s,y,z-4*s),(x+1*s,y+.7,z+1*s),"yellow","l4" if 0 else "flat")
    for i,w in enumerate((3,2.2,1.4,.6)): p.box((x-w*s,y,z+(1+i)*s),(x+w*s,y+.7,z+(2+i)*s),"yellow","flat")
def arc(R,cy,flat=1.0,n=16): return ng(n,R,(0,cy),1,flat)
def pump3(p,col,open_,ay=8,R=13.2,W=6,X=24,Z=24,ny=8,nr=6.4,big=0,cy=None):
    cy=ay+2.5 if cy is None else cy; m=[]; n=16; H=arc(R,cy,n=n)
    top=lambda q:{i:(None,None) for i in range(n) if (q[i][1]+q[(i+1)%n][1])/2>ay+1.4}
    low=lambda q:{i:(None,None) for i in range(n) if (q[i][1]+q[(i+1)%n][1])/2<=ay+1.4}
    clampy=lambda q:[(a,max(.4,b)) for a,b in q]
    H=clampy(H); S=clampy(arc(R*.74,cy-.5*(R/13),n=n)); T=clampy(arc(max(5,R*.40),ay,n=n)); w2=W+R*.17; w3=w2+R*.26; w4=w3+R*.13
    g={i:("plain","pane") for i in range(n)}
    def shell(sel,mat,st,over={}):
        f=lambda q:{**{k:v for k,v in sel(q).items()},**over}
        loft(p,H,-W,H,W,"x",mat,st,f(H),False,"iron" if open_ else None)
        for s in(-1,1): loft(p,H,s*W,S,s*w2,"x",mat,st,f(H),False,"iron" if open_ else None); loft(p,S,s*w2,S,s*w3,"x",mat,st,f(H),False,"iron" if open_ else None); loft(p,S,s*w3,T,s*w4,"x",mat,st,f(H),False,"iron" if open_ else None)
    shell(top,col,"coat")
    if open_:
        lo_=low(H); W2=W+1.5
        loft(p,H,-W,H,W,"x","plain","pane",lo_,False,"iron")
        for s in(-1,1):
            loft(p,H,s*W,S,s*w2,"x","plain","pane",lo_,False,"iron"); loft(p,S,s*w2,S,s*w3,"x",col,"coat",lo_,False,"iron"); loft(p,S,s*w3,T,s*w4,"x",col,"coat",lo_,False,"iron")
            for Q0,Q1,t in((H,clampy(arc(R+.7,cy,n=n)),s*W),(S,clampy(arc(R*.74+.7,cy-.5*(R/13),n=n)),s*w2)): loft(p,Q1,t-.8,Q1,t+.8,"x","iron","coat",lo_,False,"iron")
    else:
        shell(low,col,"coat")
        for s in(-1,1):
            q=clampy(arc(R+.7,cy,n=n)); loft(p,q,s*W-1,q,s*W+1,"x","iron","coat",low(H),False); [quad(p,skin("iron",1,1,"l2"),[MAP["x"](*q[i],t),MAP["x"](*q[(i+1)%n],t),MAP["x"](*H[(i+1)%n],t),MAP["x"](*H[i],t)]) for t in(s*W-1,s*W+1) for i in range(n) if i not in low(H)]
        # name plate and arrows
        yy=cy+R; p.box((-3.4-big,yy-.6,-5-big),(3.4+big,yy+1.4,5+big),col,"coat" if 0 else "flat"); bigarrow(p,yy+1.4,-.6,s=1+big*.25)
    # split flange with its bolts
    F=R+2.2; p.box((-w3-1,ay+.3,-F),(w3+1,ay+2.6,F),"iron","frame"); k=np.linspace(-w3+.6,w3-.6,4+big*2)
    boltrow(p,k,(-F+1.3,F-1.3),ay-.6,ay+4)
    # gland, bearing houses with oilers, coupling guard
    for s in(-1,1):
        cyl(p,"x",s*w4,s*(w4+1.6),max(4,R*.3),(0,ay),"iron"); a,b2=s*(X-7-2*big),s*(X-1.6); br=5.2+1.6*big
        cyl(p,"x",a,b2,br,(0,ay),col); 
        for t in(a,s*(X-3)): cyl(p,"x",t,t+s*1.5,br+.8,(0,ay),"iron")
        bolts(p,"x",s*(X-1.6),s*(X-.9),br-1.4,(0,ay),6); cyl(p,"x",s*(X-1.6),s*X,3.2,(0,ay),"iron")
        p.box((min(a,b2)+.5,2,-4-big*2),(max(a,b2)-.5,ay-br+2,4+big*2),"iron")
        xm=(a+b2)/2; oiler(p,xm,ay+br-.3,0,1+big*.35); p.box((xm-1.6,ay-1.5,br-.4),(xm+1.6,ay+1.5,br+1),"amber","flat"); p.box((xm-2.2,ay-2.1,br-.6),(xm+2.2,ay+2.1,br+.6),"brass","flat")
        tube(p,[(s*(w4+.8),ay+max(4,R*.3)+.2,0),(s*(w4+.8),ay+br+2.2,0),(xm,ay+br+2.2,0)] if not big else [(s*(w4+.8),ay+R*.3,0),(s*(w4+.8),ay+br+3,0),(xm,ay+br+3,0)],.6)
    # nozzles: from the hull down to the pipe, flanged, with gauge and seal line
    for s in(-1,1):
        q0=ng(16,nr,(0,max(ny,nr+.5))); q1=ng(16,PIPE+.2,(0,ny)); z0,z1=s*R*.55,s*(Z-8 if big else Z-6)
        loft(p,q0,z0,q0,s*(R+1.5+big*2),"z",col,ends=False); loft(p,q0,s*(R+1.5+big*2),q1,z1,"z",col,ends=False); loft(p,q1,z1,q1,s*Z,"z",col,ends=False); fl(p,"z",s*(Z-2.2),s*Z,7.8,(0,ny))
        if big: qq=inset(q0,-.9); loft(p,qq,s*(R+1),qq,s*(R+3.5),"z","iron")
        zg=s*(Z-5.2); ndial(p,(0,ny+PIPE+7+big,zg),"z",3.4+big*.5,ny+PIPE-.3)
        tube(p,[(s*3.4,ny+4.8,zg),(s*6.8,ny+4.8,zg),(s*6.8,ay+4.5 if big else ay+5,zg),(s*6.8,ay+4.5 if big else ay+5,s*(R*.86)) ],.55)
    # yellow guards over the open shaft, lifting eyes
    for s in(-1,1):
        a,b2=sorted((s*(w4+1.6),s*(X-7-2*big)))
        if b2-a>1: p.box((a,ay+3.6,-3),(b2,ay+4.4,3),"yellow","flat"); [p.box((a,ay-1,z-.4),(b2,ay+4.4,z+.4),"yellow","flat") for z in(-3.2,3.2)]
        if not open_: x=s*(w2+w3)/2; p.box((x-.8,cy+R*.70,-1.9),(x+.8,cy+R*.70+3.4,-.8),"iron","flat"); p.box((x-.8,cy+R*.70,.8),(x+.8,cy+R*.70+3.4,1.9),"iron","flat"); p.box((x-.9,cy+R*.70+2.4,-2),(x+.9,cy+R*.70+3.6,2),"iron","flat")
    # base frame
    for s in(-1,1): z=sorted((s*(R*.62),s*(R*.62+3.5+big))); p.box((-X+1,0,z[0]),(X-1,2.4,z[1]),"iron","frame")
    for x in(-X+4,0,X-4): p.box((x-2.5,.1,-R*.7),(x+2.5,2,R*.7),"iron","frame")
    if ay>12:
        for s in(-1,1):
            for x in(-w2+2,w2-2): z=sorted((s*R*.5,s*R*.85)); p.box((x-2,2,z[0]),(x+2,ay-R*.45,z[1]),"iron","frame")
    # impeller with curved-looking blades and the oil it stands in
    r=min(R*.86,ay-.1 if ay<12 else 99); w=Part(); hb=W*.62
    for a in range(0,360,45): w.box((-hb,r*.22,-.6),(hb,r*.62,.6),"brass","flat",rot=(0,a,(0,0,0))); w.box((-hb,r*.55,-.6+r*.06),(hb,r*.98,.6+r*.06),"brass","flat",rot=(0,a+9,(0,0,0)))
    for s in(-1,1): loft(w,ng(16,r),s*hb,ng(16,r*.93),s*(hb+.9),"x","copper",ends=False); qa,qb=ng(16,r),ng(16,r*.62); [quad(w,skin("copper",1,1,"l3" if i%2 else "l2"),[MAP["x"](*qa[i],s*hb),MAP["x"](*qa[(i+1)%16],s*hb),MAP["x"](*qb[(i+1)%16],s*hb),MAP["x"](*qb[i],s*hb)]) for i in range(16)]
    cyl(w,"x",-hb-2.5,hb+2.5,max(2.6,r*.24),mat="iron"); m.append((w,(0,ay,0),1,0))
    lv=ay+3.1; b=S if 0 else H; p.box((-w3+1,ay+2.4,-R+1.5),(w3-1,lv,R-1.5),"oil","fluid2") if False else None
    return m
def nterminal(col):
    p=Part().box((-8,-8,-8),(8,-6.4,8),"iron","bolt"); cyl(p,"y",-6.4,6.5,6.3,mat=col); cyl(p,"y",-3,-1.4,6.9,mat="iron")
    cyl(p,"z",-6,-4,PIPE,mat=col); fl(p,"z",-8,-5.8,7.6)
    for s in(-1,1): cyl(p,"x",s*4,s*6.6,4.2,mat=col); fl(p,"x",s*6.3,s*8,5.4,k=6); face(p,ng(12,3.2),"x",s*8.05,"dark",s)
    cyl(p,"z",4,6.6,4.2,mat=col); fl(p,"z",6.3,8,5.4,k=6); face(p,ng(12,3.2),"z",8.05,"dark",1)
    fl(p,"y",6.5,8.4,6); loft(p,ng(12,3.6),8.4,ng(12,2),12,"y",col); cyl(p,"y",12,12.8,2.6,mat="brass"); p.box((-.8,12.8,-.8),(.8,17,.8),"andesite","flat"); wheel(p,V((0,16.4,0)),6.2)
    return p


def eye(p,x,y,z=0,s=1):
    for k in(-1,1): p.box((x-.8*s,y,z+k*1.5*s-.6*s),(x+.8*s,y+3*s,z+k*1.5*s+.6*s),"iron","flat")
    p.box((x-.9*s,y+2.6*s,z-2.2*s),(x+.9*s,y+3.8*s,z+2.2*s),"iron","flat")
def large(col,open_):
    """axially split, three stages between two bearings; shaft at y 24, pipes at y 8"""
    p=Part(); m=[]; ay=24; c=(0,ay); n=16
    top=lambda q:{i:("plain","pane") for i in range(n) if (q[i][1]+q[(i+1)%n][1])/2>ay+1.4} if open_ else {}
    def lo(ra,a,rb,b2): qa,qb=ng(n,ra,c),ng(n,rb,c); loft(p,qa,a,qb,b2,"x",col,faces=top(qa),ends=False,inside="iron" if open_ else None)
    # the outline from one end to the other: end cover, stage, neck, big middle stage, neck, stage, end cover
    prof=[(-27,6.5),(-24,11),(-22.5,13.4),(-13.5,13.4),(-11.5,11.2),(-9.5,16),(-7.5,17.2),(7.5,17.2),(9.5,16),(11.5,11.2),(13.5,13.4),(22.5,13.4),(24,11),(27,6.5)]
    for (a,ra),(b2,rb) in zip(prof,prof[1:]): lo(ra,a,rb,b2)
    for x,r in((-18,13.9),(18,13.9),(-7,17.7),(7,17.7)):
        q=ng(n,r,c); hide={} ; loft(p,q,x-.9,q,x+.9,"x","iron",faces=hide,ends=False); q2=ng(n,r-1.2,c)
        for t in(x-.9,x+.9): [quad(p,skin("iron",1,1,"l2"),[V((t,q[i][1],q[i][0])),V((t,q[(i+1)%n][1],q[(i+1)%n][0])),V((t,q2[(i+1)%n][1],q2[(i+1)%n][0])),V((t,q2[i][1],q2[i][0]))]) for i in range(n)]
    # the split: a plate that follows the outline
    for a,b2,w in((-26,-22,13),(-22.5,-13,15.8),(-13,-9.6,14.6),(-9.6,9.6,19.8),(9.6,13,14.6),(13,22.5,15.8),(22,26,13)):
        for s in(-1,1): z=sorted((s*(w-4.6),s*w)); p.box((a,ay-1.3,z[0]),(b2,ay+1.3,z[1]),"iron","frame")
    boltrow(p,(-20.5,-15.2,15.2,20.5),(-14.2,14.2),ay-2,ay+2.6); boltrow(p,(-7.5,-2.5,2.5,7.5),(-18.2,18.2),ay-2,ay+2.6)
    # crossover: what leaves the outer stages goes over the top to the middle one
    if not open_:
        z=-6
        for s in(-1,1): cyl(p,"y",35,40.6,3,(s*18,z),col); fl(p,"y",38,39.4,4.2,(s*18,z),k=6); cyl(p,"z",z-3.6,z+3.6,3.5,(s*18,41.6),"iron")
        cyl(p,"x",-17,17,3,(z,41.6),col,ends=False); cyl(p,"x",-1.4,1.4,3.6,(z,41.6),"iron")
        p.box((-4,40.4,.5),(4,42.2,10),col,"flat"); bigarrow(p,42.2,5.4,s=1.0); [eye(p,s*18,37.2,3.4) for s in(-1,1)]
    # bearings, their pedestals, oil
    for s in(-1,1):
        cyl(p,"x",s*27,s*28.6,5.2,c,"iron"); cyl(p,"x",s*31,s*38.4,6.4,c,col); [cyl(p,"x",s*t,s*(t+1.5),7.2,c,"iron") for t in(31,36.4)]; bolts(p,"x",s*38.4,s*39.1,4.8,c,8); cyl(p,"x",s*38.4,s*40,3.4,c,"iron")
        a,b2=sorted((s*31.5,s*38)); p.box((a,6,-5.5),(b2,18.4,5.5),"iron","bolt"); p.box((a-1.5,4,-8),(b2+1.5,6.2,8),"iron","frame")
        oiler(p,s*34.8,30.2,0,1.25); p.box((s*34.8-1.8,ay-1.8,6),(s*34.8+1.8,ay+1.8,7.4),"amber","flat"); p.box((s*34.8-2.4,ay-2.4,5.8),(s*34.8+2.4,ay+2.4,7.1),"brass","flat")
        a,b2=sorted((s*28.6,s*31)); p.box((a,ay+4,-3.4),(b2,ay+5,3.4),"yellow","flat"); [p.box((a,ay-3,z-.5),(b2,ay+5,z+.5),"yellow","flat") for z in(-3.6,3.6)]
        # feet under the split
        for z in(-1,1): u=sorted((z*7,z*12.6)); p.box((s*18-3,4,u[0]),(s*18+3,20,u[1]),"iron","bolt")
    # pipes leave low, straight out of the middle stage
    for s in(-1,1):
        q0=ng(16,8.6,(0,12.5)); q1=ng(16,7.4,(0,9.4)); q2=ng(16,PIPE+.2,(0,8)); loft(p,q0,s*(15.4 if open_ else 6),q0,s*17,"z",col,ends=False); loft(p,q0,s*17,q1,s*25,"z",col,ends=False); loft(p,q1,s*25,q2,s*33,"z",col,ends=False); loft(p,q2,s*33,q2,s*40,"z",col,ends=False); fl(p,"z",s*37.8,s*40,7.8,(0,8))
        qq=inset(q0,-.8); loft(p,qq,s*17,qq,s*19.4,"z","iron"); ndial(p,(0,24.6,s*30),"z",4.2,14.6); p.box((-4.5,0,s*31-2),(4.5,2.4,s*31+2),"iron","frame")
    # concrete plinth with a steel edge, oil console on it
    p.box((-39,0,-15),(39,3.4,15),"andesite","frame"); [p.box((-39.3,2.4,z-.7),(39.3,4,z+.7),"iron","flat") for z in(-15,15)]; [p.box((x-.7,2.4,-15.6),(x+.7,4.05,15.6),"iron","flat") for x in(-39,39)]
    p.box((9.5,3.4,16),(27,5,25),"iron","frame") ; p.box((9.5,0,16),(27,3.4,25),"andesite","frame"); cyl(p,"x",11,22,3.6,(20.6,9),"amber"); [cyl(p,"x",t,t+1,4.1,(20.6,9),"iron") for t in(10.6,16,21.6)]; p.box((23,5,17.6),(26.4,15,23.6),"iron","bolt"); p.box((23.6,10.4,23.6),(25.8,13.6,24),"green","flat"); ndial(p,(16.5,17,20.6),"z",2.7,12.4)
    tube(p,[(13,12,20.6),(13,21,20.6),(34.8,21,20.6),(34.8,21,7.6)],.75); tube(p,[(11.6,10,20.6),(6.6,10,20.6),(6.6,10,18.5)],.6)
    tube(p,[(-34.8,20,7.6),(-34.8,20,17.4),(9.6,20,17.4),(9.6,8,17.4)] if False else [(-34.8,20,7.4),(-34.8,20,16.6),(-34.8,5.2,16.6),(9.4,5.2,16.6)],.75)
    # rotor
    def imp(r,hb):
        w=Part()
        for a in range(0,360,45): w.box((-hb,r*.22,-.6),(hb,r*.62,.6),"brass","flat",rot=(0,a,(0,0,0))); w.box((-hb,r*.55,-.6+r*.06),(hb,r*.98,.6+r*.06),"brass","flat",rot=(0,a+9,(0,0,0)))
        for s in(-1,1):
            loft(w,ng(16,r),s*hb,ng(16,r*.93),s*(hb+.9),"x","copper",ends=False); qa,qb=ng(16,r),ng(16,r*.62); [quad(w,skin("copper",1,1,"l3" if i%2 else "l2"),[V((s*hb,qa[i][1],qa[i][0])),V((s*hb,qa[(i+1)%16][1],qa[(i+1)%16][0])),V((s*hb,qb[(i+1)%16][1],qb[(i+1)%16][0])),V((s*hb,qb[i][1],qb[i][0]))]) for i in range(16)]
        cyl(w,"x",-hb-3,hb+3,2.9,mat="iron"); return w
    if open_: m+=[(imp(14.6,4.6),(0,ay,0),1,0),(imp(11,2.6),(-18,ay,0),1,12),(imp(11,2.6),(18,ay,0),1,12)]
    return p,m
def utility(col):
    """one block. shaft in from -x, suction at +x, discharge up; origin = middle of the block"""
    p=Part(); cyl(p,"x",-2.6,2.6,6.4,mat=col,n=16); [cyl(p,"x",t,t+1.1,6.9,mat="iron",n=16) for t in(-3.1,2)]; bolts(p,"x",2.9,3.5,5.9,n=8,s=.55)
    loft(p,ng(16,5.2),3.1,ng(16,3.8),5,"x",col,ends=False); cyl(p,"x",5,6.6,3.8,mat=col); fl(p,"x",6.4,8,5.2,k=6)
    loft(p,ng(12,3.6),3,ng(12,3.6),6.6,"y",col,ends=False); fl(p,"y",6.5,8,5.2,k=6)
    cyl(p,"x",-7.2,-3,3.7,mat=col); cyl(p,"x",-7.9,-6.6,4.3,mat="iron"); [p.box((x-.45,-3.2,-4.4),(x+.45,3.2,4.4),col,"flat") for x in(-5.6,-4.2)]
    oiler(p,-4.9,3.6,0,.62); p.box((-7.5,-8,-5),(5,-6.6,5),"iron","frame"); [p.box((-1.6,-6.8,s*4.4-1),(1.6,-4,s*4.4+1),"iron","flat") for s in(-1,1)]; p.box((-6.4,-6.8,-1.6),(-4.2,-3.4,1.6),"iron","flat")
    ndial(p,(4.4,6.9,4.6),"z",2.3); p.box((4,2.6,4.1),(4.8,4.8,5.1),"brass","flat"); return p
def feed(col):
    """three blocks long, one wide. shaft in from -x, suction on the +z side of the last block, discharge up from the middle one"""
    p=Part(); R=6.3
    cyl(p,"x",-7,19,R,mat=col,n=16)
    fl(p,"x",-9.4,-7,7.6,n=16,k=12); fl(p,"x",18.6,20.6,7.6,n=16,k=12); loft(p,ng(16,5.4),20.6,ng(16,3.4),23.2,"x",col); 
    for x in(-4.6,6.6,11.4): cyl(p,"x",x,x+1.3,R+.55,mat="iron",n=16)
    # discharge up, suction to the side
    cyl(p,"y",4,6.4,4.2,(0,0),col); fl(p,"y",6.2,8,5.6,k=6); cyl(p,"z",4,6.4,4.2,(16,0),col); fl(p,"z",6.2,8,5.6,(16,0),k=6)
    # drive end: open frame, bearing, collar
    cyl(p,"x",-11,-9.4,4.6,mat="iron"); [p.box((-16,y-.9,z-.9),(-9.4,y+.9,z+.9),col,"flat") for y in(-4,4) for z in(-4,4)]
    cyl(p,"x",-21.6,-15.6,5.2,mat=col); [cyl(p,"x",t,t+1.4,5.9,mat="iron") for t in(-22.4,-16.4)]; bolts(p,"x",-23,-22.4,4,n=6,s=.6); cyl(p,"x",-24,-22.4,3,mat="iron")
    oiler(p,-18.6,5,0,.85); p.box((-20,-1.3,4.9),(-17.2,1.3,5.8),"amber","flat")
    # balance line along the barrel, gauges
    tube(p,[(-3.4,5.9,3.4),(-3.4,7.6,3.4),(9.2,7.6,3.4),(9.2,5.9,3.4)],.55)
    ndial(p,(12.6,11.6,0),"z",2.9,6); ndial(p,(-11.6,10.2,0),"z",2.6,4.4)
    p.box((-23,-8,-6),(22,-6.7,6),"iron","frame"); [p.box((x-1.6,-6.8,s*4.6-1),(x+1.6,-3.4,s*4.6+1),"iron","flat") for x in(-6,14) for s in(-1,1)]; p.box((-20.8,-6.8,-3),(-16.6,-4.4,3),"iron","flat")
    return p

LCD={}; RATED={}
MOT=dict(small=(5.6,14,8),medium=(6.6,46,8),large=(17,46,24))
def motor(col,R,L,ay,big=0):
    """body from x=0 to x=-L, shaft out at +x; ay = shaft height over the ground"""
    p=Part(); c=(0,ay); k=R/7.0
    cyl(p,"x",-L*.80,-L*.14,R*.88,c,col,16)
    n=int(16+8*big)
    for i in range(n):
        a=360/n*(i+.5); p.box((-L*.78,ay+R*.8,-.35*k**.4),(-L*.16,ay+R,.35*k**.4),col,"flat" if 0 else "l2" and "flat",rot=(0,a,(0,ay,0)))
    # end shields, fan cowl with its grille
    cyl(p,"x",-L*.16,-L*.09,R*1.0,c,"iron",16); loft(p,ng(16,R*.86,c),-L*.09,ng(16,R*.5,c),-L*.015,"x",col); cyl(p,"x",-L*.015,0,R*.4,c,"iron",16); bolts(p,"x",-L*.09,-L*.09+.9*k,R*.84,c,8,.6*k**.5)
    cyl(p,"x",-L*.84,-L*.77,R*1.0,c,"iron",16); cyl(p,"x",-L*.985,-L*.84,R*.93,c,col,16)
    for r,g in((.72,.2),(.5,.3),(.28,.4)): cyl(p,"x",-L*.985-g,-L*.985,R*r,c,"iron" if r!=.5 else "dark",16)
    # feet: a steel leg with a rib, on a plate that is bolted down
    for s in(-1,1):
        for x in(-L*.68,-L*.26):
            z=sorted((s*R*.38,s*R*.86)); h0=1.1*k**.6; p.box((x-1.5*k,h0,z[0]),(x+1.5*k,ay-R*.55,z[1]),"steel","frame"); g=sorted((s*R*.86,s*R*.98)); p.box((x-.3*k,h0,g[0]),(x+.3*k,ay-R*.7,g[1]),"steel","worn")
            z=sorted((s*R*.28,s*R*1.02)); p.box((x-2.5*k,0,z[0]),(x+2.5*k,h0,z[1]),"iron","bolt"); [hexa(p,"y",h0,h0+.55*k**.5,a,b,.5*k**.5) for a in(x-2*k,x+2*k) for b in(s*R*.42,s*R*.9)]
    # terminal box on top: FE socket, TFMG insulator, two terminals for wires
    w,h,dz=L*.36,R*.5,R*.72; x0=-L*.70; y0=ay+R*(.56 if R==6.6 else .7); p.box((x0,y0,-dz),(x0+w,y0+h,dz),"iron","bolt"); p.box((x0-.4,y0+h-.8,-dz-.4),(x0+w+.4,y0+h+.5,dz+.4),"steel","frame"); t=y0+h+.5
    s=.55*k**.75; xs=[x0+w*f for f in(.2,.5,.8)]
    p.box((xs[0]-1.1*s,t,-1.4*s),(xs[0]+1.1*s,t+1.3*s,1.4*s),"red","flat"); p.box((xs[0]-.5*s,t+1.3*s,-.8*s),(xs[0]+.5*s,t+1.36*s,.8*s),"dark","flat")
    if s<.8:  # too small for round ones
        p.box((xs[1]-.5,t,-.5),(xs[1]+.5,t+1,.5),"white","flat"); p.box((xs[1]-.25,t+1,-.25),(xs[1]+.25,t+1.4,.25),"copper","flat")
    else:
        q=lambda r:ng(8,r*s,(xs[1],0)); loft(p,q(1.3),t,q(1.3),t+.8*s,"y","white"); loft(p,q(.8),t+.8*s,q(.8),t+1.4*s,"y","white"); loft(p,q(1.2),t+1.4*s,q(1.2),t+2.1*s,"y","white"); loft(p,q(.55),t+2.1*s,q(.55),t+3*s,"y","copper")
    # the terminals for wires, plus and minus; wire/Studs.java knows where they are
    for z,m in((.38*R,"red"),(-.38*R,"blue")): r=.95*k**.45; p.box((xs[2]-r,t,z-r),(xs[2]+r,t+1.1,z+r),"white","flat"); p.box((xs[2]-r*.62,t+1.1,z-r*.62),(xs[2]+r*.62,t+2,z+r*.62),m,"flat")
    # little display on the box, facing +z
    m=min(w*.42,h*.8); xm,ym=x0+w/2,y0+h*.46
    for z in(-1,1):  # a dark screen on both sides; MotorRenderer writes on it
        q=lambda a,g:sorted((z*(dz+a),z*(dz+g))); a,g=q(0,.7); p.box((xm-m-.4,ym-m*.6-.4,a),(xm+m+.4,ym+m*.6+.4,g),"brass","flat"); a,g=q(.7,.75); p.box((xm-m,ym-m*.6,a),(xm+m,ym+m*.6,g),"lcd","flat")
    # the name plate at the end of the box: MotorRenderer writes the rated volts on it
    # It reaches out past the end shield and its bolts: set back on the box, the shield and the lifting eye hid the volts.
    b=min(dz*.7,h*1.2); xn=-L*.035; p.box((x0+w,ym-h*.3-.5,-b-.5),(xn,ym+h*.3+.5,b+.5),"iron","bolt"); p.box((xn,ym-h*.3-.3,-b-.3),(xn+.5,ym+h*.3+.3,b+.3),"brass","flat"); p.box((xn+.5,ym-h*.3,-b),(xn+.55,ym+h*.3,b),"lcd","flat"); RATED[R]=(round(2-(xn+.6),2),round(ym,2),round(h*.055,3))
    LCD[R]=(round(-xm,2),round(ym,2),round(dz+.79,2),round(m*.06,3))
    eye(p,-L*.81,ay+R*.9,0,.6*k**.7); return p  # at the back, nothing to read there

def kit():
    """High Voltage Kit: a box over the terminal box of the large motor, two big insulators where its terminals were, and a flange for a power duct"""
    p=Part(); x0,x1=-33,-14.8; p.box((x0,42.6,-12.75),(x1,46.4,12.75),"steel","frame"); p.box((x0+4.4,46.4,-4),(x1-5,47.2,4),"steel","bolt"); fl(p,"y",47.2,48,4.4,(-22,0),k=6)
    for z,m in((6.4,"red"),(-6.4,"blue")):
        q=lambda r:ng(10,r,(-19,z)); y=46.4
        for r in(2.3,2.1,1.9): loft(p,q(r),y,q(r*.93),y+.8,"y","white"); loft(p,q(r*.62),y+.8,q(r*.62),y+1.2,"y","white"); y+=1.2
        loft(p,q(1.6),y,q(1.6),50.6,"y",m); p.box((-17.4,44.4,z-1.3),(-14.7,45.4,z+1.3),m,"flat")
    p.box((-14.8,43,-3),(-14.6,46,3),"yellow","worn"); return p

# ---------------------------------------------------------------- the parts, one model each
C = "paint"
def parts():
    out = {}
    out["pipe"] = body(Part(), -8, 8)
    low = line_flange(Part(), -8, 1); high = line_flange(Part(), 8, -1, True); band_ = band8(Part())
    # what one sees of a flange only where the line is open: its face, from the wall of the pipe to the seal
    def mouth(o, s): p = Part(); ring8(p, o + s * .02, -s, ch(7.3, 2.85), ch(5.2, 2.15), tf(4, 27, 6, 2)); return p
    # a bend is too short to look into: one would see out at its other end. Dark and shut, a little way in
    def plug(o, s): p = Part(); p.poly(skin("dark", 1, 1, "l2"), [V((*a, o + s * 2)) for a in ch()], [(.5, .5)] * 8, (0, 0, -s)); return p
    for ax, R in (("z", None), ("x", RY(90)), ("y", RX(-90))):
        for n, src in (("plug_low", plug(-8, 1)), ("plug_high", plug(8, -1)), ("flange_low", low), ("flange_high", high), ("band", band_), ("mouth_low", mouth(-8, 1)), ("mouth_high", mouth(8, -1))): out[f"pipe_{n}_{ax}"] = Part().add(src, R=R)
    # window: TFMG's glass pipe texture on the flats, steel corners
    p = out["pipe_window"] = Part(); body(p, -8, 8, skip=(0, 2, 4, 6)); q = ch()
    for i in (0, 2, 4, 6):
        a, b = q[i], q[i + 1]; o = V((a[0] + b[0], a[1] + b[1], 0)); pts = [V((*a, -8)), V((*b, -8)), V((*b, 8)), V((*a, 8))]
        for side in (o, -o): tq(p, tf(0, 9, 16, 6, "steel_glass_fluid_pipe"), pts, side, True)
    p = out["pipe_window_band"] = Part(); [collar(p, a, b, 5.5, 2.3, "paint_b", "", "l1") for a, b in ((-7.8, -6.1), (6.1, 7.8))]
    arms = ((1, 0, 0), (0, 0, -1)); out["pipe_bend"] = line_sweep(Part(), arms, PH, PC, 0, 1, 6)
    out["pipe_bend_band"] = line_sweep(Part(), arms, 5.5, 2.3, .34, .66, 2, "paint_b")
    out["pipe_end"] = line_flange(body(Part(), -8, 7), 7.5, -1, False, True)
    out["pipe_lone"] = line_flange(line_flange(body(Part(), -7, 7), 7.5, -1, False, True), -7.5, 1, False, True)
    out["pipe_item"] = Part()  # one straight piece with both its joints and open ends, exactly the parts the game puts together for a pipe that lies alone
    for q in ("pipe", "pipe_flange_low_z", "pipe_flange_high_z", "pipe_mouth_low_z", "pipe_mouth_high_z"): out["pipe_item"].add(out[q])
    out["pipe_end_band"] = band8(Part())
    band = lambda p: (collar(p, -1.3, 1.3, 5.7, 2.35, "iron"), p.box((-1.6, 5.3, -1), (1.6, 7.9, 1), "iron"))
    p = out["support"] = nsupport(); band(p)
    p = out["support_bend"] = Part(); x, z = 2.34, -2.34
    p.box((x - 4.5, -8, z - 4.5), (x + 4.5, -6.6, z + 4.5), "andesite", "frame"); p.box((x - 1.6, -6.6, z - 1.6), (x + 1.6, -5.0, z + 1.6), "iron")
    p = out["clamp"] = Part(); band(p); p.box((-6.5, -10, -4), (6.5, -8, 4), "iron", "bolt")
    for s in (-1, 1): p.box((s * 5 - 1.4, -8, -1.8), (s * 5 + 1.4, -2.6, 1.8), "iron"); [p.box((s * 5.6 - .8, -8, z - .8), (s * 5.6 + .8, -7.2, z + .8), "steel", "flat") for z in (-3, 3)]
    p = out["hanger"] = Part(); collar(p, -1.3, 1.3, 5.7, 2.35, "iron"); p.box((-7.6, 8, -3), (7.6, 10, 3), "iron", "bolt")
    for s in (-1, 1): p.box((s * 6.9 - 1, -1.4, -1.5), (s * 6.9 + 1, 1.4, 1.5), "iron", "flat"); p.box((s * 7 - .5, 1.4, -.5), (s * 7 + .5, 8, .5), "steel", "flat")
    p = out["terminal"] = nterminal(C); ndial(p, (-6.0, 12.2, 5.6), "z", 3.2, -6.4)
    p.box((3.6, -6.4, 3.6), (7.9, 9, 7.9), "iron", "bolt"); p.box((4.5, 4, 7.9), (7.1, 7.4, 8.1), "green", "flat"); p.box((7.9, 4, 4.5), (8.1, 7.4, 7.1), "green", "flat"); oiler(p, 5.8, 9, 5.7, .9)
    for name, open_ in (("pump", False), ("pump_open", True)):
        p = out[name] = Part(); m = pump3(p, C, open_)
        p.f = [f for f in p.f if max(v[1] for v in f[1]) > .02]  # nothing sees what lies on the ground
    out["pump_impeller"] = Part().add(m[0][0], (0, 8, 0))
    p = out["pump_shaft"] = Part(); p.box((-24, 6, -2), (24, 10, 2), "steel", "ph"); [p.box((x - .5, 5.7, -2.3), (x + .5, 10.3, 2.3), "iron", "flat") for x in (-14.4, 14.4)]
    for name, open_ in (("large_pump", False), ("large_pump_open", True)):
        p, m2 = large(C, open_); p.f = [f for f in p.f if max(v[1] for v in f[1]) > .02]; out[name] = p
    w = out["large_pump_impeller"] = Part(); [w.add(q, a) for q, a, *_ in m2]
    p = out["large_pump_shaft"] = Part(); p.box((-40, 22, -2), (40, 26, 2), "steel", "ph"); [p.box((x - .6, 21.6, -2.4), (x + .6, 26.4, 2.4), "iron", "flat") for x in (-29.8, 29.8)]
    out["utility_pump"] = utility(C); out["feed_pump"] = feed(C)
    p = out["utility_pump_shaft"] = Part(); p.box((-8, -2, -2), (-5, 2, 2), "steel", "flat")
    p = out["feed_pump_shaft"] = Part(); p.box((-24, -2, -2), (-9, 2, 2), "steel", "ph"); p.box((-13.2, -2.8, -2.8), (-11.8, 2.8, 2.8), "iron", "bolt")
    for k, (R, L, ay) in MOT.items():
        down = 16 if k == "large" else 0  # the core sits one up
        out[k + "_motor"] = Part().add(motor(C, R, L, ay, k == "large"), (6, -down, 0)); print(k, "lcd: back %s up %s out %s scale %s" % (round(LCD[R][0] + 2, 2), *LCD[R][1:]))
        print(k, "plate: back %s up %s scale %s" % RATED[R])
        r = {"small": 2, "medium": 2, "large": 3}[k]
        p = out[k + "_motor_shaft"] = Part(); p.box((3, 8 - r, -r), (8, 8 + r, r), "steel", "ph"); p.box((5.9, 8 - r - .5, -r - .5), (6.9, 8 + r + .5, r + .5), "iron", "bolt")
    p = out["extra_large_motor_shaft"] = Part(); p.box((4.6, 4, -4), (8, 12, 4), "steel", "ph"); cyl(p, "x", 4.4, 6.4, 6.4, (0, 8), "iron", 12); bolts(p, "x", 6.2, 7.2, 5.2, (0, 8), 6, .8)
    out["large_motor_kit"] = Part().add(kit(), (6, -16, 0)); out["high_voltage_kit_motor"] = Part().add(kit(), (24, -43, 0))
    # Tap, open end to +z, the pipeline it sits on runs along x in the middle of the block behind (z -16): the pipeline's own steel, flanges and bolts,
    # a saddle clamped round the line, a hand wheel and a box for the readout. The wheel is a part of its own, client/TapRenderer turns it.
    def tap(up):
        p = Part(); sad = Part(); h, c = 6.05, 2.5
        body(sad, -5.4, 5.4, h, c, inside=False)
        for z, s_ in ((-5.4, -1), (5.4, 1)): ring8(sad, z, s_, ch(h, c), ch(), tf(4, 27, 6, 2))
        for z in (-3.7, 3.7):  # two straps with their bolts
            q = Part(); edge8(q, z - .8, z + .8, 6.7, 2.75); [ring8(q, z + e * .8, e, ch(6.7, 2.75), ch(6, 2.45), tf(4, 27, 6, 2)) for e in (-1, 1)]; sad.add(q)
            for y in (-1, 1): sad.box((-7.9, y * 1.5 - 1.1, z - 1), (-6.5, y * 1.5 + 1.1, z + 1), "iron", "flat"); hexa(sad, "y", y * 2.6, y * 3.6, -7.2, z, .8)
        p.add(sad, (0, 0, -16), (RZ(90) if up else RZ(0)) @ RY(90))
        body(p, -8, 8); p.add(body(Part(), 2, 5), (0, 0, -13)); edge8(p, -10.6, -9.3, 6.0, 2.5); ring8(p, -9.3, 1, ch(6.0, 2.5), ch(), tf(4, 27, 6, 2))
        line_flange(p, -5, 1); line_flange(p, -5, -1, True); line_flange(p, 8, -1); ring8(p, 7.98, 1, ch(7.3, 2.85), ch(5.2, 2.15), tf(4, 27, 6, 2))
        q = ch(5.55, 2.32); loft(p, q, -.6, q, 3.6, "z", faces={i: ("paint_b", PF[i] + "b") for i in range(8)}, ends=False); [lip8(p, z, s_, q, ch(), "paint_b", "l1") for z, s_ in ((-.6, -1), (3.6, 1))]
        cyl(p, "y", 4.6, 6.4, 3, (0, 1.5), "rim"); fl(p, "y", 6.2, 7.4, 3.5, (0, 1.5), k=6); cyl(p, "y", 7.4, 8.8, 1.6, (0, 1.5), "brass"); p.box((-.55, 8.8, .95), (.55, 11, 2.05), "andesite", "flat")
        p.box((-3.6, 7.6, -8.7), (3.6, 13, -1.5), "iron", "frame"); p.box((-1.4, 5, -6.4), (1.4, 7.8, -3.6), "iron", "flat")
        for a, b in (((-3, 8.2, -1.5), (3, 12.4, -1.4)), ((-3, 8.2, -8.8), (3, 12.4, -8.7)), ((3.6, 8.2, -8.1), (3.7, 12.4, -2.1)), ((-3.7, 8.2, -8.1), (-3.6, 12.4, -2.1))): p.box(a, b, "lcd", "flat")
        return p
    out["pipeline_tap"] = tap(False); out["pipeline_tap_upright"] = tap(True)
    import bigpipe_models; out.update(bigpipe_models.parts(sys.modules[__name__]))
    p = out["pipeline_tap_wheel"] = Part(); wheel(p, V((0, 0, 0)), 3.4); p.box((-.5, -.8, -.5), (.5, 1.2, .5), "andesite", "flat")
    p = out["pipeline_tap_item"] = Part().add(out["pipeline_tap"]); p.add(out["pipeline_tap_wheel"], (0, 11, 1.5))
    # Control valve along z (flows to +z) with an actuator on top; manifold: a hub with six flanges, inlets get a green collar.
    p = out["control_valve"] = Part(); cyl(p, "z", -6.6, 6.6, 4, mat=C); [fl(p, "z", *sorted((s * 6.4, s * 8)), 5.4, k=6) for s in (-1, 1)]; [face(p, ng(12, 3), "z", s * 8.05, "dark", s) for s in (-1, 1)]; cyl(p, "y", -5, 3, 4.8, mat=C)
    cyl(p, "y", 3, 4.2, 3, mat="iron"); [p.box((x * 2 - .5, 3.6, -.5), (x * 2 + .5, 6.4, .5), "steel", "flat") for x in (-1, 1)]; cyl(p, "y", 6, 8, 5.2, mat="yellow"); cyl(p, "y", 8, 8.9, 3.4, mat="yellow"); cyl(p, "y", 8.9, 9.8, 1.2, mat="brass"); cyl(p, "y", 4.2, 6, .8, mat="brass")
    p.box((3.4, 4.6, -1.6), (4.4, 6.2, 1.6), "iron", "flat"); p.box((-.8, -1.2, 4.2), (.8, 1.2, 5), "green", "flat")
    # Fire monitor: a stand with a swivel, and the gun that turns on it (looks to +z, turns around the middle of its block).
    p = out["fire_monitor"] = Part(); fl(p, "y", -8, -6.4, 6, k=8); cyl(p, "y", -6.4, 0, 3, mat="red")
    # Four matching hose connections on the fixed stand, below the swivel.
    branch = Part()
    fl(branch, "z", 6.4, 8, 3.6, (0, -3.4), k=6)
    cross = Part()
    cyl(cross, "z", -6.6, 6.6, 2.2, (0, -3.4), "red")
    p.add(cross).add(cross, R=RY(90))
    for angle in range(0, 360, 90): p.add(branch, R=RY(angle))
    for y in (3.2, 4.9): cyl(p, "y", y, y + 1.7, 2.4, mat="brass", ends=False)
    fl(p, "y", 6.5, 8, 2.9, k=6)
    fl(p, "y", 0, 1.4, 4.4, k=6); cyl(p, "y", 1.4, 3.2, 2.4, mat="brass")
    p.box((2.4, -2.6, -1.2), (4.2, .4, 1.2), "yellow", "frame")
    p = out["fire_monitor_gun"] = Part(); cyl(p, "x", -3.4, 3.4, 2.2, mat="brass"); [cyl(p, "x", *sorted((s * 3.4, s * 4.2)), 1.4, mat="iron") for s in (-1, 1)]; cyl(p, "z", -4, 9, 1.9, mat="red"); fl(p, "z", 1.6, 2.8, 2.9, k=6); loft(p, ng(12, 1.9), 9, ng(12, 2.9), 13, "z", "red", ends=False, inside="dark"); ring(p, "z", 12.4, 13.4, 2.5, 3.2, "brass"); cyl(p, "z", -5.4, -4, 2.6, mat="iron")
    [p.box((s * 2.2 - .4, -.4, -10), (s * 2.2 + .4, .4, -4), "iron", "flat") for s in (-1, 1)]; p.box((-3, -.6, -10.6), (3, .6, -9.6), "dark", "flat")
    whole = out["fire_monitor_item"] = Part().add(out["fire_monitor"], (0, 0, 0)); whole.add(out["fire_monitor_gun"], (0, 4.5, 0))
    # Metering valve: the same way round, with a till on top that shows the price to both sides.
    p = out["metering_valve"] = Part(); cyl(p, "z", -6.6, 6.6, 4, mat="rim"); [fl(p, "z", *sorted((s * 6.4, s * 8)), 5.4, k=6) for s in (-1, 1)]; [face(p, ng(12, 3), "z", s * 8.05, "dark", s) for s in (-1, 1)]; cyl(p, "y", -5, 0, 4.8, mat="rim"); cyl(p, "y", -1, 1, 3, mat="iron")
    p.box((-3.6, 1, -6), (3.6, 8, 6), "brass", "frame"); [p.box(*((min(s * 3.6, s * 3.9), 1.8, -5.2), (max(s * 3.6, s * 3.9), 7.2, 5.2)), "lcd", "flat") for s in (-1, 1)]; p.box((-.4, 8, -3), (.4, 8.05, 3), "dark", "flat"); p.box((-1.4, -.4, 4.4), (1.4, 1, 5.4), "green", "flat")
    p = out["manifold"] = Part(); p.box((-5.4, -5.4, -5.4), (5.4, 5.4, 5.4), C, "bolt")
    for ax in "xyz":
        for s in (-1, 1): cyl(p, ax, *sorted((s * 5.4, s * 6.8)), 3.8, mat=C); fl(p, ax, *sorted((s * 6.6, s * 8)), 5, k=6); face(p, ng(12, 2.8), ax, s * 8.05, "dark", s)
    p = out["manifold_in"] = Part(); cyl(p, "z", -6.7, -5.35, 4.5, mat="green")
    # Pylon: a tapering lattice, one piece for every block of height. The arms go along x, the wires along z. Client PylonRenderer.ENDS says where they hang.
    def bar(p, a, b, t, mat=C):
        a, b = V(a), V(b); d = b - a; L = d.length; u = (d.cross(V((0, 1, 0))) if abs(d.y) < L * .9 else d.cross(V((1, 0, 0)))); u = u / u.length * t; w = d.cross(u); w = w / w.length * t; sk = tex(mat, "worn", max(1, round(L)), max(1, round(2 * t)))
        for o, s in ((u, w), (w, u), (u * -1, w), (w * -1, u)): p.poly(sk, [a + o - s, b + o - s, b + o + s, a + o + s], [(0, 1), (1, 1), (1, 0), (0, 0)], o)
    wide = lambda g: 17 - 11 * (g + 8) / 138 if g < 130 else 6 if g < 200 else max(.4, 6 * (222 - g) / 22)
    whole = Part()
    for k in range(14):
        p = Part(); g0, g1 = 16 * k - 8, (16 * k + 8 if k < 13 else 222); a, b = wide(g0), wide(g1); at_ = lambda x, g, z: (x, g, z)
        q0, q1 = [(-a, -a), (a, -a), (a, a), (-a, a)], [(-b, -b), (b, -b), (b, b), (-b, b)]
        for i in range(4):
            j = (i + 1) % 4; bar(p, (q0[i][0], g0, q0[i][1]), (q1[i][0], g1, q1[i][1]), 1.1 if k < 8 else .9)
            (m, n) = (i, j) if k % 2 else (j, i); bar(p, (q0[m][0], g0, q0[m][1]), (q1[n][0], g1, q1[n][1]), .55)
            if k % 2 and k < 13: bar(p, (q1[i][0], g1, q1[i][1]), (q1[j][0], g1, q1[j][1]), .6)
        for arm, reach, h in ((150, 52, 14), (198, 36, 12)):
            if not g0 <= arm < g1 + (.1 if k == 13 else 0): continue
            for s in (-1, 1):
                tip = (s * (reach + 2), arm, 0)
                for z in (-1, 1): bar(p, (s * 6, arm, z * 6), tip, .8); bar(p, (s * 6, arm + h, z * wide(arm + h)), (s * (reach + 2), arm + .8, 0), .6)
                for f in (.33, .66): x = s * (6 + (reach - 4) * f); z = 6 * (1 - f); bar(p, (x, arm, -z), (x, arm, z), .45); bar(p, (x, arm, 0), (x, arm + h * (1 - f) + .4, 0), .45)
                cyl(p, "y", arm - 11.5, arm, .6, (s * reach, 0), "iron", 6); [cyl(p, "y", arm - 3 - i * 3, arm - 1.4 - i * 3, 1.9, (s * reach, 0), "brass" if i == 1 else "white", 8) for i in range(3)]
        if k == 0:
            for x in (-1, 1):
                for z in (-1, 1): p.box((x * 17 - 3, -8, z * 17 - 3), (x * 17 + 3, -5.5, z * 17 + 3), "andesite", "frame")
            p.box((-6, -8, -5), (6, 5, 5), C, "coat"); p.box((-6.5, 5, -5.5), (6.5, 6.2, 5.5), "iron", "frame"); p.box((-3, -3, 5), (3, 2.4, 5.5), "iron", "bolt"); p.box((-1.2, -.6, 5.5), (1.2, 1.2, 5.8), "amber", "flat"); [(cyl(p, "y", 6.2, 8, 1.4, (x, 0), "white", 8), cyl(p, "y", 8, 9.4, .9, (x, 0), m, 8)) for x, m in ((-3.4, "red"), (3.4, "blue"))]
        whole.add(p, (0, 0, 0)); out[f"power_pylon{k}"] = Part().add(p, (0, -16 * k, 0))
    out["power_pylon_item"] = whole
    # Pipe bridge: a truss along z.
    p = out["pipe_bridge"] = Part()
    for s in (-1, 1):
        p.box((s * 6 - 1, 5.6, -8), (s * 6 + 1, 7.9, 8), C, "flat"); p.box((s * 6 - 1, -8, -8), (s * 6 + 1, -5.9, 8), C, "flat"); p.box((s * 6 - .7, -5.9, -.8), (s * 6 + .7, 5.6, .8), C, "flat")
        d = Part(); d.box((-.45, -.6, -7.1), (.45, .6, 7.1), "iron", "flat")
        for t in (-1, 1): p.add(d, V((s * 6, -.15, t * 4.2)), RX(t * 54))
        p.box((s * 6 - 1.2, 3.6, -1.8), (s * 6 + 1.2, 5.7, 1.8), "iron", "bolt"); 
    for z in (-6, 0, 6): p.box((-5, 5.8, z - .9), (5, 7.4, z + .9), "iron", "flat"); p.box((-5, -7.6, z - .6), (5, -6.6, z + .6), "iron", "flat")
    # Loading arm: column (takes dye) and three jointed pieces, each with its joint at the block's middle, pointing +x. Riveted girders in a fork, the
    # fuel pipe between them, cast iron weights; yellow only as hazard stripes.
    # The foot is Create's own (base and cogwheel of its Mechanical Arm, up to y 2 here); everything in this file turns on it.
    p = out["loading_arm"] = Part(); hub(p, "y", 1.6, 3.4, 6.4, n=12, sheet=CAST); fl(p, "y", 3.4, 5.2, 6, n=8); cyl(p, "y", 5.2, 26, 4.4, mat=C, n=8); fl(p, "y", 22.6, 24.6, 6.2, n=8)
    q = ng(8, 4.75)
    for i in range(8):
        a, b = q[i], q[(i + 1) % 8]; tq(p, tf(i * 4 % 16, 4, 4, 5, HAZ), [V((a[0], 12, a[1])), V((b[0], 12, b[1])), V((b[0], 17, b[1])), V((a[0], 17, a[1]))], V((a[0] + b[0], 0, a[1] + b[1])))
    lip = ng(8, 4.3)
    for t, s_ in ((12, -1), (17, 1)):
        for i in range(8): p.poly(skin("iron", 1, 1, "l1"), [V((q[i][0], t, q[i][1])), V((q[(i + 1) % 8][0], t, q[(i + 1) % 8][1])), V((lip[(i + 1) % 8][0], t, lip[(i + 1) % 8][1])), V((lip[i][0], t, lip[i][1]))], [(0, 1), (1, 1), (1, 0), (0, 0)], (0, s_, 0))
    hub(p, "y", 24.6, 27.4, 6.6, n=12, sheet=CAST); hub(p, "y", 27.4, 28.8, 5.6, n=12, sheet=CAST)       # turntable
    beam(p, (-3.6, 28.8, -3.1), (3.6, 36, 3.1), GIRDER, 1); hub(p, "z", -3.2, 3.2, 4.4, (0, 35))          # head, inside the fork of the boom
    b = Part(); b.box((-3.2, 5.6, 4.2), (3.2, 11.4, 6.8), "andesite", "frame"); b.box((-2.2, 8.4, 6.8), (2.2, 10.4, 7), "iron", "flat")
    b.box((-1.8, 8.8, 7), (-.3, 9.9, 7.2), "amber", "flat"); b.box((.3, 8.8, 7), (1.8, 9.9, 7.2), "green", "flat"); b.box((-1.9, 6.4, 6.8), (-.5, 7.8, 7.5), "red", "flat"); b.box((.8, 6.4, 6.8), (1.4, 7.8, 7.9), "brass", "flat"); p.add(b)

    p = out["loading_arm_boom"] = Part()
    for s in (-1, 1):
        z0, z1 = sorted((s * 3.4, s * 5)); beam(p, (-13, -3, z0), (42.6, 3, z1), GIRDER, 0)
        for x, r in ((0, 5), (40, 4.6)): hub(p, "z", *sorted((s * 5, s * 6)), r, (x, 0)); hexa(p, "z", *sorted((s * 6, s * 7.2)), x, 0, 2.1, mat="oldbrass", caps=(s < 0, s > 0))
        z = s * 5.06
        tq(p, tf(2, 5, 9, 6, HAZ), [V((25, -3, z)), V((34, -3, z)), V((34, 3, z)), V((25, 3, z))], (0, 0, s))
    loft(p, ng(8, 2.3), 5, ng(8, 2.3), 35, "x", "rim", ends=False); [fl(p, "x", a, a + 1.4, 3.3, n=8, k=4) for a in (5, 19.4, 33.6)]
    for x in (8, 15, 29):
        for y in (-3.2, 2.2): beam(p, (x - 1, y, -3.4), (x + 1, y + 1, 3.4), CAST, 2)
    hub(p, "x", 7, 20, 1.7, (0, -4.9), n=8, sheet=CAST, crop=(5, 5, 6, 6)); cyl(p, "x", 20, 31, .9, (0, -4.9), "stud", 8)            # hydraulic cylinder
    for x in (7.6, 31): p.box((x - 1, -5.9, -1.2), (x + 1, -3, 1.2), "iron")
    for i in range(3): beam(p, (-20.6 + i * 3.4, -5.6 + (i == 0) * .8, -5.8), (-17.8 + i * 3.4, 5.6 - (i == 0) * .8, 5.8), CAST, 1, cap=CAST)
    for y in (-3.4, 3.4): hexa(p, "x", -21.6, -20.6, y, 0, 1.2, caps=(True, False))

    p = out["loading_arm_reach"] = Part(); hub(p, "z", -3.3, 3.3, 4.2); beam(p, (3, -2.6, -2.4), (45, 2.6, 2.4), GIRDER, 0)
    for s in (-1, 1):
        beam(p, (43, -2.2, min(s * 2.4, s * 3.8)), (51, 2.2, max(s * 2.4, s * 3.8)), GIRDER, 0); tq(p, tf(1, 5, 9, 5, HAZ), [V((33, -2.6, s * 2.46)), V((42, -2.6, s * 2.46)), V((42, 2.6, s * 2.46)), V((33, 2.6, s * 2.46))], (0, 0, s))
        hub(p, "z", *sorted((s * 3.8, s * 4.7)), 3.4, (49, 0), crop=(3, 3, 10, 10)); hexa(p, "z", *sorted((s * 4.7, s * 5.8)), 49, 0, 1.7, mat="oldbrass", caps=(s < 0, s > 0))
    q = ng(8, 1.8, (0, 4.6)); loft(p, q, 8, q, 42, "x", "rim", ends=False); [fl(p, "x", a, a + 1.3, 2.7, (0, 4.6), n=8, k=4) for a in (8, 24, 40.7)]
    for x in (14, 34): beam(p, (x - .8, 2.6, -2.2), (x + .8, 5.4, 2.2), CAST, 2)

    p = out["loading_arm_drop"] = Part(); hub(p, "z", -2.3, 2.3, 3.4, crop=(3, 3, 10, 10)); loft(p, ng(8, 2.6), -9.6, ng(8, 2.6), -2.4, "y", "rim", ends=False); fl(p, "y", -9.8, -8, 4.2, n=8, k=6)
    cyl(p, "y", -18, -9.8, 2.5, mat="dark"); [cyl(p, "y", -17.4 + i * 1.5, -16.5 + i * 1.5, 3.2, mat="iron", n=8) for i in range(5)]
    fl(p, "y", -19.4, -17.6, 4.4, n=8, k=6); loft(p, ng(8, 4.6), -22, ng(8, 3.4), -19.4, "y", "iron"); beam(p, (3.6, -19, -.7), (7, -17.9, .7), CAST, 0); p.box((6.2, -19.4, -1), (7.8, -17.5, 1), "red", "flat")
    p = out["loading_arm_item"] = Part().add(out["loading_arm"]); u, v = math.radians(62), math.radians(-38); e = V((40 * math.cos(u), 35 + 40 * math.sin(u), 0))
    p.add(out["loading_arm_boom"], V((0, 35, 0)), RZ(62)); p.add(out["loading_arm_reach"], e, RZ(-38)); p.add(out["loading_arm_drop"], e + V((49 * math.cos(v), 49 * math.sin(v), 0)))
    for n in ("loading_arm", "loading_arm_boom", "loading_arm_reach", "loading_arm_drop", "loading_arm_item"):  # nothing on it is new: dull bolts
        out[n].f = [(skin("worn", 1, 1, t.split("_")[1]) if t.startswith("stud_l") else tex("worn", "flat", 1, 1) if t.startswith("stud_") else t, a, b) for t, a, b in out[n].f]
    # Light posts: foot with the whole pole, and the lamp by itself so it glows. The front is +z.
    for name, up in (("light_post", 5), ("solar_light_post", 4)):
        p = out[name] = Part(); top = up * 16 - 8; p.box((-5, -8, -5), (5, -6.8, 5), "iron", "bolt"); loft(p, ng(8, 3.6), -6.8, ng(8, 2.2), -1, "y", C); cyl(p, "y", -1, top, 1.7, mat=C, n=8)
        for y in range(8, top, 16): cyl(p, "y", y - .7, y + .7, 2.2, mat="iron", n=8)
        p.box((-2.2, 1, 1.4), (2.2, 7, 2.6), "iron", "frame"); p.box((-1, 3.4, 2.6), (1, 5, 2.9), "amber", "flat"); p.box((-1.6, -5.6, 3), (1.6, -3, 4.6), "red", "flat")
    for lit, glass in ((False, "dark"), (True, "white")):
        n = "_lit" if lit else ""
        p = out["light_post_lamp" + n] = Part(); cyl(p, "y", -8, 1, 1.7, mat=C, n=8); p.box((-7.4, 0, -1.2), (7.4, 2, 1.2), "iron", "frame"); cyl(p, "y", 2, 3.6, 2.1, mat="brass", n=8)
        for s in (-1, 1): p.box((s * 5 - 2.8, -2.4, -3.4), (s * 5 + 2.8, 0, 3.4), C, "coat"); p.box((s * 5 - 2.2, -3, -2.8), (s * 5 + 2.2, -2.4, 2.8), glass, "flat"); p.box((s * 5 - 2.95, -2.6, -3.6), (s * 5 + 2.95, -2, 3.6), "brass", "flat")
        p = out["solar_light_post_lamp" + n] = Part(); cyl(p, "y", -8, 3, 1.7, mat=C, n=8); p.box((-1, -2.6, 0), (1, -1.4, 6), "iron", "flat"); p.box((-2.8, -4, 2), (2.8, -1.8, 8), C, "coat"); p.box((-2.2, -4.6, 2.6), (2.2, -4, 7.4), glass, "flat")
        t = (-22, (0, 4, 0)); p.box((-9, 3.6, -7), (9, 4.8, 7), "iron", "frame", rot=(0, t[0], t[1])); [p.box((-8.3 + i * 4.2, 4.8, -6.4 + j * 4.35), (-4.4 + i * 4.2, 5, -2.3 + j * 4.35), "blue", "flat", rot=(0, t[0], t[1])) for i in range(4) for j in range(3)]
    p = out["battery_cabinet"] = Part(); p.box((-7.6, -8, -7.6), (7.6, 7.6, 6.6), C, "coat")
    for x in (-8, 6.6):
        for z in (-8, 5.8): p.box((x, -8, z), (x + 1.4, 8, z + 1.4), "brass", "frame")
    for y in (-8, 6.6): p.box((-8, y, -7.8), (8, y + 1.4, 7), "brass", "frame")
    p.box((-5.8, -5.8, 6.6), (.6, 5.8, 7), "iron", "bolt"); [p.box((-5, -4.8 + i * 2.6, 7), (-.2, -3.2 + i * 2.6, 7.2), "dark", "flat") for i in range(4)]; p.box((1.8, -5, 6.6), (5.8, 5, 6.9), "dark", "flat")
    for s, m in ((-1, "red"), (1, "blue")): p.box((s * 3.4 - 1.2, 8, -1.2), (s * 3.4 + 1.2, 8.6, 1.2), m, "flat")
    for i in range(4): p = out[f"battery_bar{i + 1}"] = Part(); p.box((2.4, -4.4 + i * 2.3, 6.9), (5.2, -2.6 + i * 2.3, 7.3), "green" if i else "amber", "flat")
    p = out["breaker_panel"] = Part(); p.box((-8, -8, -8), (8, 8, 5), C, "coat"); p.box((-8, -8, 5), (8, 8, 6), "brass", "frame"); p.box((-6.6, -6.8, 6), (6.6, 6.8, 6.3), "dark", "flat")
    p.box((-3, -3, -8.05), (3, 3, -8), "red", "flat"); [p.box((-6, 4 - i * 3.4, 6.3), (.2, 6 - i * 3.4, 6.5), "iron", "flat") for i in range(4)]
    for i in range(4):
        y = 5 - i * 3.4; p = out[f"breaker{i + 1}_on"] = Part(); p.box((1.4, y - 1.1, 6.3), (4, y + 1.1, 6.8), "iron", "flat"); p.box((2.7, y - .7, 6.8), (3.8, y + .7, 7.8), "white", "flat"); p.box((4.8, y - .6, 6.3), (6, y + .6, 6.6), "green", "flat")
        p = out[f"breaker{i + 1}_off"] = Part(); p.box((1.4, y - 1.1, 6.3), (4, y + 1.1, 6.8), "iron", "flat"); p.box((1.6, y - .7, 6.8), (2.7, y + .7, 7.8), "white", "flat"); p.box((4.8, y - .6, 6.3), (6, y + .6, 6.6), "red", "flat")
    for on in (False, True):
        p = out["siren" + ("_on" if on else "")] = Part(); p.box((-5, -5, -8), (5, 5, -6.6), "iron", "bolt"); p.box((-1.4, -1.4, -6.6), (1.4, 1.4, -4), "iron", "flat"); cyl(p, "z", -4.6, -1, 3.2, mat="iron"); loft(p, ng(12, 2.4), -1, ng(12, 5.8), 4.6, "z", "red", ends=False, inside="dark"); ring(p, "z", 4.2, 5, 5.2, 6, "brass")
        cyl(p, "y", 3, 4, 2.4, (0, -3.6), "brass", 8); cyl(p, "y", 4, 6, 1.7, (0, -3.6), "red" if on else "dark", 8)
    # The control room looks towards +z. WallRenderer draws the pictures and the frame of a wall.
    p = out["lcd_panel"] = Part(); p.box((-8, -8, -8), (8, 8, -2.6), "iron", "bolt"); p.box((-7.9, -7.9, -2.6), (7.9, 7.9, -2.4), "lcd", "flat")
    p = out["control_desk"] = Part(); p.box((-8, -8, -7), (8, -6, 6), "iron", "frame"); p.box((-7.4, -6, -6.4), (7.4, 4.5, 4), C, "coat"); p.box((-5.8, -4.6, 4), (5.8, 3.2, 4.5), "iron", "bolt"); p.box((-1.4, .8, 4.5), (1.4, 1.6, 5.1), "brass", "flat")
    p.box((-8, 4.5, -8), (8, 6.5, 8), "brass", "frame"); p.box((-7.2, 6.5, -7.2), (7.2, 6.55, 7.2), "andesite", "flat")
    p.box((-7, 6.5, 1.6), (2.4, 7.2, 6.2), "iron", "flat"); [p.box((-6.5 + i * 1.45, 7.2, 2 + j * 1.35), (-5.4 + i * 1.45, 7.6, 3 + j * 1.35), "white", "flat") for i in range(6) for j in range(3)]
    cyl(p, "y", 6.5, 7.3, 2.1, (5.2, 4.2), "yellow"); cyl(p, "y", 7.3, 8.8, 1.5, (5.2, 4.2), "red")
    p.box((-3, 6.5, -4.4), (3, 7.3, .4), "iron", "flat"); p.box((-1, 7.3, -3), (1, 10.4, -1), "iron", "flat"); p.box((-7.8, 9.4, -3.6), (7.8, 21.4, -1), "brass", "frame"); p.box((-6.9, 10.3, -1), (6.9, 20.5, -.9), "lcd", "flat"); p.box((-5, 11.5, -4.6), (5, 19, -3.6), "iron", "bolt")
    p = out["control_computer"] = Part(); p.box((-7.4, -8, -7.4), (7.4, 23.4, 6.6), C, "coat")
    for x in (-8, 6.6):
        for z in (-7.6, 5.6): p.box((x, -8, z), (x + 1.4, 23.6, z + 1.4), "brass", "frame")
    for y in (-8, 22.2): p.box((-8, y, -7.6), (8, y + 1.4, 7.1), "brass", "frame")
    for y in range(-5, 8, 2): p.box((-5.6, y, 6.6), (5.6, y + .9, 7.1), "iron", "flat")
    p.box((-5.8, 9.6, 6.6), (5.8, 21, 6.9), "dark", "flat")
    for j in range(4): p.box((-5.2, 10.3 + j * 2.6, 6.9), (5.2, 12.3 + j * 2.6, 7.3), "iron", "flat"); [p.box((.6 + i * 1.5, 11 + j * 2.6, 7.3), (1.5 + i * 1.5, 11.7 + j * 2.6, 7.5), ("green", "amber", "green")[(i + j) % 3], "flat") for i in range(3)]
    p.box((-7, 23.6, -6), (7, 24.6, 5.6), "iron", "frame")
    p = out["control_box"] = Part(); p.box((-8, -8, -8), (8, 8, 6), "iron", "bolt"); p.box((-7, -7, 6), (7, 7, 7), "brass", "frame"); p.box((-3.4, -3.4, 7), (3.4, 3.4, 8), "red", "flat"); [p.box((x - 1.2, 8 - .1, -1.2), (x + 1.2, 8.05, 1.2), "green", "flat") for x in (-4, 4)]
    p = out["sorting_valve"] = Part(); p.box((-8, -8, -8), (8, -6.8, 8), "iron", "bolt"); cyl(p, "y", -6.8, 5, 6, mat=C); cyl(p, "y", 3.6, 5.6, 6.6, mat="iron")
    for s in (-1, 1): cyl(p, "x", s * 4, s * 6.6, 4.2, mat=C); fl(p, "x", s * 6.4, s * 8, 5.4, k=6); cyl(p, "z", s * 4, s * 6.6, 4.2, mat=C); fl(p, "z", s * 6.4, s * 8, 5.4, k=6)
    face(p, ng(12, 3.2), "z", 8.05, "dark", 1); [face(p, ng(12, 3.2), "x", s * 8.05, "dark", s) for s in (-1, 1)]
    cyl(p, "y", 5.6, 6.8, 3.2, mat=C); fl(p, "y", 6.6, 8, 4.4, k=6); face(p, ng(12, 2.6), "y", 8.05, "dark", 1); p.box((-.7, 5.6, -6.4), (.7, 6.4, -4.4), "red", "flat")
    # Instruments look towards +z. The head is drawn around its own middle: 2.5 lower on top of a pipe, 2 further back at its side.
    for wall in (0, 1):
        at = (0, 0, -2) if wall else (0, -2.5, 0)
        def stem(p):
            if wall: p.box((-1.6, -1.6, -12.5), (1.6, 1.6, -4), "iron", "flat"); p.box((-3.4, -3.4, -10.2), (3.4, 3.4, -9), "steel", "bolt")
            else: p.box((-1.6, -12.5, -1.6), (1.6, -6, 1.6), "iron", "flat"); p.box((-3.4, -10.2, -3.4), (3.4, -9, 3.4), "steel", "bolt")
            return p
        p = Part().box((-7, -4.9, -3), (7, 4.9, 3), "iron", "bolt"); p.box((-6.4, -4, 3), (6.4, 4, 3.6), "brass", "flat"); p.box((-5.8, -3.4, 3.6), (5.8, 3.4, 3.66), "lcd", "flat"); p.box((-5, 4.9, -1), (-3.4, 5.9, 1), "green", "flat"); p.box((-2.6, 4.9, -1), (-1, 5.6, 1), "red", "flat")
        out["flow_meter" + "_wall" * wall] = stem(Part()).add(p, at)
        p = Part().box((-7.6, -3.3, -.7), (7.6, 3.3, .7), "steel", "flat"); [p.box((x - .5, y - .5, -.9), (x + .5, y + .5, .9), "iron", "flat") for x in (-7.2, 7.2) for y in (-2.9, 2.9)]
        if wall: q = Part(); [q.box((x - .8, -2, -12), (x + .8, 2, -9.4), "iron", "flat") for x in (-4, 4)]; out["pipe_label_wall"] = q.add(p, (0, 0, -8.9))
        else: out["pipe_label"] = stem(Part()).add(p, at)
        p = Part(); cyl(p, "z", -2.4, 2.2, 6.2, (0, 0), "brass", 12); ring(p, "z", 2.2, 3.4, 5.1, 6.2, "brass"); q = ng(12, 5.1); f = MAP["z"]
        p.poly(tex("white", "flat", 8, 8), [f(*v, 2.3) for v in q], [(0, 0)] * 12, V((0, 0, 1)))
        for i in range(11):  # 270 degrees of marks, the last ones red
            t = math.radians(225 - 27 * i); c, w = (3.95 * math.cos(t), 3.95 * math.sin(t)), .45 if i % 5 else .7
            p.box((c[0] - w, c[1] - w, 2.3), (c[0] + w, c[1] + w, 2.42), "red" if i > 7 else "dark", "flat")
        out["pressure_gauge" + "_wall" * wall] = stem(Part()).add(p, at)
    p = out["pressure_gauge_needle"] = Part(); p.box((-.35, -1.2, 2.6), (.35, 4, 2.9), "red", "flat"); p.box((-.9, -.9, 2.5), (.9, .9, 3.1), "dark", "flat")
    for k, m in (("green", "green"), ("amber", "amber"), ("red", "red")):
        p = out["alarm_lamp_" + k] = Part(); p.box((-4, -8, -4), (4, -6.4, 4), "iron", "bolt"); p.box((-3.2, -6.4, -3.2), (3.2, -5.4, 3.2), "brass", "flat")
        q = ng(8, 2.6); loft(p, q, -5.4, q, -1.4, "y", m, "flat"); loft(p, q, -1.4, ng(8, 1.4), .2, "y", m, "flat")
        for a in (45, 135, 225, 315): x, z = 3.1 * math.cos(math.radians(a)), 3.1 * math.sin(math.radians(a)); p.box((x - .3, -5.4, z - .3), (x + .3, .6, z + .3), "iron", "flat")
        p.box((-2.6, .5, -2.6), (2.6, 1.3, 2.6), "iron", "bolt"); ring(p, "y", -3.6, -3, 2.7, 3.2, "iron", n=8)
    import unit_models, sys as _s; unit_models.add(out, _s.modules[__name__]); import power_models; power_models.add(out, _s.modules[__name__])
    import gas_models; gas_models.add(out, _s.modules[__name__])
    return out


# ---------------------------------------------------------------- files
def pack(size):
    """Every little texture once, with its border repeated around it so that neighbours do not bleed in from afar"""
    sheet = np.zeros((size, size, 4)); at = {}; x = y = row = 0
    for k in sorted(IM, key=lambda k: (-IM[k].shape[0], -IM[k].shape[1], k)):
        h, w = IM[k].shape[:2]
        if x + w + 2 > size: x, y, row = 0, y + row, 0
        assert y + h + 2 <= size, "the sheet is full"
        sheet[y:y + h + 2, x:x + w + 2] = np.pad(IM[k], ((1, 1), (1, 1), (0, 0)), "edge"); at[k] = (x + 1, y + 1, w, h); x += w + 2; row = max(row, h + 2)
    print("textures", len(IM), "sheet used to row", y + row, "of", size)
    return sheet, at


PLAIN = ["furnace_mid", "furnace_left", "furnace_right", "furnace_stack", "big_furnace_mid", "big_furnace_left", "big_furnace_right", "big_furnace_stack", "cooling_mid", "cooling_left", "cooling_right", "cooling_fan", "cooling_ring", "cooling_open", "cooling_in", "train_mid", "train_drum", "train_left", "train_right", "chiller", "exchanger", "separator", "expander", "coldbox", "vaporizer",
         "treatment", "electrolyzer", "generator", "small_generator", "transformer", "big_transformer", "line_transformer", "big_motor", "nozzle_small", "nozzle_big", "nozzle_blind", "tw3_leaf-none_1", "tw3_leaf-up_1", "tw3_leaf-down_1"]  # machines from afar, without bolts and small edges
FAR = ["loading_arm_steel", "loading_arm_plain", "loading_arm_paint", "loading_arm_boom", "loading_arm_reach", "loading_arm_drop", "pump_impeller", "large_pump_impeller"]


PLATE = "steel_fluid_tank_connected"  # TFMG's large tank: plates 46 x 32 with rivets and seams, from (17, 8) in a sheet of 64


def shell(p, qa, ta, qb, tb, axis="y", per=46):
    """Wall of a round vessel from qa (at ta, below) to qb (at tb, above): TFMG's tank plates laid round it, seams and rivets in line.
    A wide eight-sided one has a plate of its own on every side, so that the seams and rivets run along the corners."""
    f = MAP[axis]; n = len(qa); round_ = max(sum(math.dist(q[i], q[(i + 1) % n]) for i in range(n)) for q in (qa, qb)); plates = min((k for k in range(1, n + 1) if n % k == 0), key=lambda k: abs(round_ / k - per)); each = n // plates
    up = math.dist((*qa[0], ta), (*qb[0], tb)); C = (f(*mid(qa), ta) + f(*mid(qb), tb)) / 2; done = 0.
    while done < up - .01:
        h = min(32., up - done); g0, g1 = 1 - done / up, 1 - (done + h) / up; at = lambda i, g: f(*[qa[i % n][j] + (qb[i % n][j] - qa[i % n][j]) * g for j in (0, 1)], ta + (tb - ta) * g)
        for i in range(n):
            k = each - 1 - i % each; pts = [at(i + 1, g0), at(i, g0), at(i, g1), at(i + 1, g1)]
            if n == 8 and 14 <= round_ / 8 <= 46:
                w = round_ / 16; m0, m1 = (pts[0] + pts[1]) / 2, (pts[2] + pts[3]) / 2; o = sum(pts, V((0, 0, 0))) / 4 - C
                tq(p, tf(17, 8, w, h, PLATE), [pts[0], m0, m1, pts[3]], o); tq(p, tf(63 - w, 8, w, h, PLATE), [m0, pts[1], pts[2], m1], o); continue
            tq(p, tf(17 + 46 * k / each, 8, 46 / each, h, PLATE), pts, sum(pts, V((0, 0, 0))) / 4 - C)
        done += h
    return p


def steeled(part, what, plates=False):
    """The same part with the materials in `what` in TFMG's own steel: the pipe texture on anything slim, the tank's plating on anything wide.
    Round things get the shine of a pipe: brightest where they face straight up or sideways, soft in between."""
    p = Part()
    for t, pts, uv in part.f:
        mat, _, style = t.rpartition("_")[0].partition("_") if t[-1].isdigit() and "x" in t.rsplit("_", 1)[-1] else (*t.partition("_")[:2], t.partition("_")[2])
        if t.split("_")[0] not in what: p.f.append((t, pts, uv)); continue
        pipes = "create:pipes" if t.startswith("copper") else "steel_pipes"  # Create's copper pipe is laid out the same way
        tf = lambda x, y, w, h, sheet=None: globals()["tf"](x, y, w, h, sheet or pipes)
        if style[:1] == "l" and style[1:].isdigit():  # one even tone: rims and end plates
            p.f.append((tf(*{0: (9, 2), 1: (7, 4), 2: (6, 5), 3: (5, 6), 4: (2, 5), 5: (3, 5)}[int(style[1:])], 1, 1), pts, [(.5, .5)] * len(pts))); continue
        if len(pts) != 4: p.f.append((tf(6, 5, 1, 1), pts, [(.5, .5)] * len(pts))); continue
        at = {tuple(c): V(q) for c, q in zip(uv, pts)}
        if len(at) != 4: p.f.append((tf(6, 5, 1, 1), pts, [(.5, .5)] * 4)); continue
        # u goes around a round body and v along it; a flat plate is turned so that v is its long side
        a, b, d, c = at[(0, 1)], at[(1, 1)], at[(0, 0)], at[(1, 0)]
        n = (pts[1] - pts[0]).cross(pts[2] - pts[0]); n = n + (pts[2] - pts[0]).cross(pts[3] - pts[0]); n = n / max(1e-9, n.length)
        w = max((b - a).length, (c - d).length); L = max((d - a).length, (c - b).length); k = int(np.argmax(np.abs(n))); flat = abs(n[k]) > .999
        if (flat or plates and w > 1.4 * L) and w > L: a, b, d, c = b, c, a, d; w, L = L, w
        card = V([float(np.sign(n[i])) if i == k else 0. for i in range(3)]); side = float(np.dot(n - card, (b - a) + (c - d))); lean = 0 if flat else math.degrees(math.acos(min(1, abs(n[k])))) / 45 * (1 if side > 0 else -1)
        if plates and w > 7 and not t.startswith("copper"):
            if flat and k != 1 and abs((d - a).y) < abs((b - a).y): a, b, d, c = d, a, c, b; w, L = L, w  # plates stand upright on walls
            nu, nv = max(1, round(w / 46)), max(1, math.ceil(L / 32 - .1)); cw = w / nu; x0, xw = (17, 46) if cw >= 26 else (40 - cw / 2, cw)
            at_ = lambda s, g: (a + (b - a) * s) * (1 - g) + (d + (c - d) * s) * g
            for i in range(nu):
                for j in range(nv): tq(p, tf(x0, 8, xw, min(32, L / nv), PLATE), [at_(i / nu, j / nv), at_((i + 1) / nu, j / nv), at_((i + 1) / nu, (j + 1) / nv), at_(i / nu, (j + 1) / nv)], n)
            continue
        if w <= 3.6: sheet, lo, hi, y0, rows, mid_, reach = pipes, 1, 7, 0, 16, 4, 3
        elif flat and w <= 7: sheet, lo, hi, y0, rows, mid_, reach = pipes, 1, 7, 0, 16, 4, 0
        elif pipes != "steel_pipes": sheet, lo, hi, y0, rows, mid_, reach = pipes, 1, 7, 0, 16, 4, 3
        else: sheet, lo, hi, y0, rows, mid_, reach = "steel_fluid_tank", 1, 15, 4, 8, 8, 7
        wide = max(1, min(hi - lo, round(w))); x = round(max(lo, min(hi - wide, mid_ + lean * reach - wide / 2))); parts_ = max(1, math.ceil(L / rows - .2))
        for i in range(parts_):
            g, h = i / parts_, (i + 1) / parts_; tall = max(1, min(rows, round(L / parts_)))
            q = [a + (d - a) * g, b + (c - b) * g, b + (c - b) * h, a + (d - a) * h]; tq(p, tf(x, y0, wide, tall, sheet), q, n)
    return p


safe = lambda m: m.replace(":", "_").replace("/", "_")


def clip(part, planes):
    """What of it lies on the inner side of all planes (normal, distance), with the texture cut along."""
    out = Part()
    for t, pts, uv in part.f:
        q = [(V(p), tuple(u)) for p, u in zip(pts, uv)]
        for n, d in planes:
            n = V(n); r = []
            for i in range(len(q)):
                (a, ua), (b, ub) = q[i - 1], q[i]; da, db = a.dot(n) - d, b.dot(n) - d
                if (da >= -1e-6) != (db >= -1e-6): k = da / (da - db); r.append((a + (b - a) * k, tuple(x + (y - x) * k for x, y in zip(ua, ub))))
                if db >= -1e-6: r.append((b, ub))
            q = r
            if len(q) < 3: break
        q = [q[i] for i in range(len(q)) if (q[i][0] - q[i - 1][0]).length > 1e-3] if len(q) >= 3 else []
        if len(q) >= 3:
            w = sum(((q[i][0] - q[0][0]).cross(q[i + 1][0] - q[0][0]) for i in range(1, len(q) - 1)), V((0, 0, 0)))
            if w.length < .02: continue
            for i in range(1, len(q) - 1, 2):  # the game wants three or four corners
                p = [q[0], q[i], q[i + 1]] + ([q[i + 2]] if i + 2 < len(q) else [])
                out.f.append((t, [c[0] for c in p], [c[1] for c in p]))
    return out


# How the big units are built by hand. "walls": layers of Tower Shell for each section. The parts are placed in any order, but not before so many layers stand. The game reads all of it from tfmgpetro_kits.json.
KITS = {
    "chiller": ("chiller", 0, [("drum", 0), ("drum", 0), ("compressor", 0), ("control_panel", 0)]),
    "train": ("train_mid", 0, [("drum", 0), ("drum", 0), ("drum", 0), ("compressor", 0), ("control_panel", 0)]),
    "exchanger": ("exchanger", 0, [("drum", 0), ("drum", 0)]),
    "separator": ("separator", 0, [("drum", 0)]),
    "treatment": ("treatment", 0, [("drum", 0), ("drum", 0), ("drum", 0)]),
    "expander": ("expander", 0, [("compressor", 0), ("compressor", 0), ("control_panel", 0)]),
    "electrolyzer": ("electrolyzer", 0, [("tube_bundle", 0), ("drum", 0), ("control_panel", 0)]),
    "vaporizer": ("vaporizer", 0, [("tube_bundle", 0), ("tube_bundle", 0), ("industrial_fan", 0)]),
    "furnace": ("furnace_mid", 11, [("burner", 0), ("burner", 0), ("burner", 0)]),
    "big_furnace": ("big_furnace_mid", 11, [("burner", 0)] * 5),
    "cooling": ("cooling_mid", 7, [("industrial_fan", 7)]),
    "coldbox": ("coldbox", 8, [("compressor", 1)]),
    "generator": ("generator", 0, [("stator", 0)] * 3 + [("rotor", 0), ("industrial_fan", 0), ("control_panel", 0)]),
    "small_generator": ("small_generator", 0, [("stator", 0)] * 2 + [("rotor", 0), ("industrial_fan", 0), ("control_panel", 0)]),
    "big_motor": ("big_motor", 0, [("stator", 0)] * 2 + [("rotor", 0), ("bushings", 0), ("control_panel", 0)]),
    "transformer": ("transformer", 0, [("transformer_core", 0)] + [("radiator", 0)] * 2 + [("bushings", 0), ("control_panel", 0)]),
    "big_transformer": ("big_transformer", 0, [("transformer_core", 0)] * 2 + [("radiator", 0)] * 4 + [("bushings", 0), ("control_panel", 0)]),
    "line_transformer": ("line_transformer", 0, [("transformer_core", 0)] * 2 + [("radiator", 0)] * 4 + [("bushings", 0), ("control_panel", 0)]),
}


def kit_models():
    """Every model the kits need, for gen_data.py."""
    return [f"{k}_l{y}" for k, (_, w, _) in KITS.items() for y in range(w)] + [f"{k}_skid" for k, (_, w, _) in KITS.items() if not w] + [f"{k}_p{i}" for k, (_, _, l) in KITS.items() for i in range(len(l))] + [f"item_{n}" for n in ("compressor", "drum", "industrial_fan", "burner", "control_panel", "stator", "rotor", "transformer_core", "radiator", "bushings")]


def cut_kits(all_):
    """The machines in the pieces they are built from: one for every layer of the walls, with an inside for as long as one can look into them, and one for every part."""
    import json
    table = {}
    for k, (name, walls, parts_) in KITS.items():
        frame = all_.pop(f"unit_{k}_frame"); boxes = []
        for y in range(walls):
            p = clip(frame, ([((0, 1, 0), y * 16)] if y else []) + ([((0, -1, 0), -y * 16 - 16)] if y < walls - 1 else []))
            p.f = p.f + [(t, pts[::-1], uv[::-1]) for t, pts, uv in p.f]
            all_[f"unit_{k}_l{y}"] = p
        if not walls: all_[f"unit_{k}_skid"] = frame
        for i, (what, after) in enumerate(parts_):
            p = all_[f"unit_{k}_p{i}"]; assert p.f, (k, i)
            pts = [q for f in p.f for q in f[1]]; boxes.append({"part": what, "after": after, "box": [round(fn(q[a] for q in pts), 1) for fn in (min, max) for a in range(3)]})
        table[k] = {"walls": walls, "parts": boxes}
    # as one holds them
    for n, m in (("compressor", "chiller_p2"), ("drum", "exchanger_p0"), ("industrial_fan", "kit_fan"), ("burner", "furnace_p0"), ("control_panel", "chiller_p3"), ("stator", "small_generator_p0"), ("rotor", "kit_rotor"), ("transformer_core", "transformer_p0"), ("radiator", "transformer_p2"), ("bushings", "transformer_p3")):
        src = all_["unit_" + m]; pts = [q for f in src.f for q in f[1]]; lo, hi = ([fn(q[a] for q in pts) for a in range(3)] for fn in (min, max)); s = 15 / max(b - a for a, b in zip(lo, hi)); c = [(a + b) / 2 for a, b in zip(lo, hi)]
        p = all_["unit_item_" + n] = Part(); p.f = [(t, [V(((q[0] - c[0]) * s, (q[1] - c[1]) * s + 8, (q[2] - c[2]) * s)) for q in pts_], uv) for t, pts_, uv in src.f]
    for n in ("unit_kit_rotor", "unit_kit_fan"): all_.pop(n)
    (OUT.parent.parent / "src/main/resources/tfmgpetro_kits.json").write_text(json.dumps(table, indent=1) + "\n")


def cut_towers(all_):
    """The whole rings of the towers built by hand, one piece for every block of the north side. The rest is turned."""
    import tower_models as T
    for name in [n for n in all_ if n.startswith("unit_tw")]:
        part, (_, w, kind) = all_.pop(name), name.split("_", 2); w = int(w[2:]) if w[2:].isdigit() else 1; h = w * 8
        def piece(key, p, cx, cz):
            if p.f: all_[key] = Part().add(p, (-cx, 0, -cz))
        mid = lambda c: (c + .5) * 16 - h
        if kind in ("riser", "clamp", "elbow"): piece(name, Part().add(part, R=RY(45)), mid(0), mid(0)); continue
        if kind == "lamp": x, z = (int((sum(p[i] for f in part.f for p in f[1]) / sum(len(f[1]) for f in part.f) + h) // 16) for i in (0, 2)); piece(f"{name}_{x}{z}", part, mid(x), mid(z)); continue
        if name.startswith("unit_twloose"): all_[name] = part; continue
        if "-" in kind:  # the door; its leaf also stands open, swung round on the hinges
            k, x = kind.split("_"); x = int(x); piece(name, part, mid(x), mid(0))
            if k.startswith(("leaf", "free")):
                hx, hz = {3: 8, 4: 0 if x == 1 else 12, 5: 8}[w] - 1.4, -(h - 2.5) - .5
                for far, to in ((-105, "w"), (-50, "h")):  # open, and on the way
                    swung = Part().add(Part().add(part, (-hx, 0, -hz)), (hx, 0, hz), RY(far)); piece(name.replace("leaf", "wide" if to == "w" else "half").replace("free", to + "free"), swung, mid(x), mid(0))
            continue
        if kind == "rungs": x = (w - 1) // 2 if w % 2 else w // 2; piece(name, part, mid(x), mid(0)); continue
        if kind in ("base", "top"):
            for x, z in [(i, 0) for i in range(w - 1)] + T.INNER[w]:
                a, b = x * 16 - h, z * 16 - h; far = 99
                piece(f"{name}_{x}" if z == 0 else f"{name}_{x}{z}", clip(part, [((1, 0, 0), a if x else -far), ((-1, 0, 0), -a - 16 if x < w - 1 else -far), ((0, 0, 1), b if z else -far), ((0, 0, -1), -b - 16)]), mid(x), mid(z))
            continue
        for x in range(w - 1):
            a, b = (math.radians(q) for q in T.span(w, x))
            planes = [((-math.sin(a), 0, math.cos(a)), 0), ((math.sin(b), 0, -math.cos(b)), 0)] + ([((0, 1, 0), 0), ((0, -1, 0), -16)] if kind.startswith("plate") else [])
            piece(f"{name}_{x}", clip(part, planes), mid(x), mid(0))
            if kind == "plate1" and w == 4 and x > 0: piece(f"unit_tw4_rest_{x}", clip(part, planes + [((-1, 0, 0), 12) if x == 1 else ((1, 0, 0), 12)]), mid(x), mid(0))  # beside a door


def write(name, part, at, size, centred):
    vs, ts, ns, lines = {}, {}, {}, []; idx = lambda d, k: d.setdefault(k, len(d) + 1); count = 0; used = []
    of = lambda t: EXT[t][0] if t in EXT else "painted" if t.split("_")[0] == "paint" else "steel"
    for mat in ["painted", "steel"] + sorted({EXT[f[0]][0] for f in part.f if f[0] in EXT}):
        faces = [f for f in part.f if of(f[0]) == mat]
        if faces: lines += [f"g {mat}", f"usemtl {safe(mat)}"]; used.append(mat)
        for t, pts, uv in faces:
            pts = [V(p) for p in pts]; keep = [i for i in range(len(pts)) if (pts[i] - pts[i - 1]).length > 1e-4]; pts, uv = [pts[i] for i in keep], [uv[i] for i in keep]
            if len(pts) < 3: continue
            n = V((0, 0, 0))
            for i in range(1, len(pts) - 1): n = n + (pts[i] - pts[0]).cross(pts[i + 1] - pts[0])
            if n.length < 1e-6: continue
            n = n / n.length; (x, y, w, h), size_ = (EXT[t][1:], 32 if EXT[t][0].endswith("pipes") else 64 if EXT[t][0].endswith("connected") else 16) if t in EXT else (at[t], size)
            for i in range(1, len(pts) - 1, 2):  # the game takes four corners at most
                k = [0, i, i + 1] + ([i + 2] if i + 2 < len(pts) else [])
                lines.append("f " + " ".join("%d/%d/%d" % (idx(vs, "%.5f %.5f %.5f" % ((pts[a][0] + 8) / 16, (pts[a][1] + centred) / 16, (pts[a][2] + 8) / 16)),
                    idx(ts, "%.6f %.6f" % ((x + uv[a][0] * w) / size_, 1 - (y + (1 - uv[a][1]) * h) / size_)), idx(ns, "%.4f %.4f %.4f" % tuple(round(float(c), 4) + 0.0 for c in n))) for a in k)); count += 1
    (OUT / f"{name}.obj").write_text("\n".join(["# made by tools/plant_models.py", f"mtllib {name}.mtl", f"o {name}"] + ["v " + v for v in vs] + ["vt " + v for v in ts] + ["vn " + v for v in ns] + lines) + "\n")
    (OUT / f"{name}.mtl").write_text("\n".join(f"newmtl {safe(m)}\nKd 1 1 1\nmap_Kd {'tfmgpetro:block/plant' if m in ('painted', 'steel') else 'create:block/' + m[7:] if m.startswith('create:') else 'tfmg:block/' + m}\n" + ("forge_TintIndex 0\n" if m == "painted" else "") for m in used))
    print(f"{name:14} {count:5} faces, x {min(v[0] for f in part.f for v in f[1]):.1f}..{max(v[0] for f in part.f for v in f[1]):.1f}, y {min(v[1] for f in part.f for v in f[1]):.1f}..{max(v[1] for f in part.f for v in f[1]):.1f}")


if __name__ == "__main__":
    from PIL import Image
    all_, size = parts(), 1024
    for k, (name, _, l) in KITS.items():  # apart before they get their textures, which adds faces
        all_[f"unit_{k}_frame"] = all_["unit_" + name].piece("")
        for m in ("in", "round"): all_[f"unit_{k}_frame"].f += all_["unit_" + name].piece(m).f
        for i in range(len(l)): all_[f"unit_{k}_p{i}"] = Part().add(all_["unit_cooling_fan"]) if k == "cooling" else all_["unit_" + name].piece(f"p{i}")
    import unit_models; unit_models.split(all_, sys.modules[__name__])
    for n in list(all_):
        if n.startswith("bigpipe_") or n.startswith("pipe_") and n.endswith(("band", "_x", "_y", "_z")): continue
        rims, paint = any(f[0].startswith("rim_") for f in all_[n].f), any(f[0].startswith("paint_") for f in all_[n].f)
        if paint: all_[n + "_steel"] = steeled(all_[n], ("rim", "paint"))  # undyed; tools/gen_data.py picks it for color 0
        if rims or n.startswith("unit"): all_[n] = steeled(all_[n], ("rim", "copper"), True) if n.startswith("unit") else steeled(all_[n], ("rim",))
    all_["unit_cooling_open"] = unit_models.opened(all_["unit_cooling_mid"], sys.modules[__name__])
    # The arm's column turns, so the game cannot tint parts of it: what takes dye is a model of its own, in white, coloured as a whole.
    col = all_["loading_arm"]
    for n, keep in (("loading_arm_paint", True), ("loading_arm_plain", False)): all_[n] = Part(); all_[n].f = [f for f in col.f if f[0].startswith("paint_") == keep]
    # From afar the small faces (bolts, edges) are less than a pixel: a second model without them, for where the graphics card does not do the work.
    def size_of(f): n = V((0, 0, 0)); [n := n + (f[1][i] - f[1][0]).cross(f[1][i + 1] - f[1][0]) for i in range(1, len(f[1]) - 1)]; return n.length / 2
    for n in FAR:
        all_[n + "_far"] = Part(); all_[n + "_far"].f = [f for f in all_[n].f if size_of((f[0], [V(p) for p in f[1]], f[2])) > 5]
    cut_towers(all_)
    cut_kits(all_)
    sheet, at = pack(size); import hidden
    holes = {t for t, (x, y, w, h) in at.items() if sheet[y:y + h, x:x + w, 3].min() < 250}
    done = hidden.drop({n: all_["unit_" + n].f for n in PLAIN if "tw3" not in n}, holes, ROOT / "art/hidden.json")
    for n, f in done.items(): print(f"{n:14} {len(all_['unit_' + n].f) - len(f)} of {len(all_['unit_' + n].f)} faces nobody can see"); all_["unit_" + n].f = f
    for n in PLAIN: all_[f"unit_{n}_far"] = Part(); all_[f"unit_{n}_far"].f = [f for f in all_["unit_" + n].f if size_of((f[0], [V(p) for p in f[1]], f[2])) > 12]
    sheet, at = pack(size)
    Image.fromarray(sheet.round().clip(0, 255).astype(np.uint8), "RGBA").save(OUT / "plant.png", optimize=True)
    for n, p in all_.items(): write(n, p, at, size, 0 if n.startswith(("pump", "large", "unit")) or "motor" in n else 8)
