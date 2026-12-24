"""Simulated fire -> cubes for the game. fire_voxels.py BIG.npz SMALL.npz CALM.npz OUT.bin.gz [--look]"""
import sys,gzip,struct
import numpy as np
LEAD,LOOP,FADE=68,56,14
# from white-hot at the burner to embers at the tips
PAL=[(255,252,226),(255,242,166),(255,224,100),(255,196,54),(255,164,34),(255,130,24),(242,100,18),(218,72,14),(186,50,14),(146,36,14)]
STEPS=[.80,.70,.60,.51,.42,.34,.26,.18,.09]
def cells(v,hgt,cell,side):
    """Mean of the simulation inside each cube, cubes centred on the burner."""
    n,X,Y,Z=v.shape; d=hgt/Z; H=int((hgt-.34)/cell); out=np.zeros((n,side,side,H),np.float32)
    ex=((np.arange(side+1)-side/2)*cell/d+X/2); ez=(np.arange(H+1)*cell+.34)/d
    c=lambda e,m:np.clip(np.round(e).astype(int),0,m)
    ix,iz=c(ex,X),c(ez,Z)
    for x in range(side):
        for y in range(side):
            if ix[x]==ix[x+1] or ix[y]==ix[y+1]: continue
            col=v[:,ix[x]:ix[x+1],ix[y]:ix[y+1]].astype(np.float32).mean((1,2))
            for z in range(H):
                if iz[z]<iz[z+1]: out[:,x,y,z]=col[:,iz[z]:iz[z+1]].mean(1)
    return out
def loop(v):
    """Ends where it began: the last frames melt into the ones before the first."""
    o=v[LEAD:LEAD+LOOP].copy()
    for k in range(FADE):
        w=(k+1)/(FADE+1); i=LOOP-FADE+k; o[i]=o[i]*(1-w)+v[LEAD-FADE+k]*w
    return o
def build(path,hgt,cell,side):
    MOUTH=max(1.1,.2/cell)
    z=np.load(path); f=z['flame']
    f=loop(cells(f,hgt,cell,side))
    n,X,Y,H=f.shape; rng=np.random.default_rng(3); grain=rng.uniform(-.055,.055,(X,Y,H))[None]
    h=np.linspace(0,1,H)[None,None,None]; r=np.hypot(*(np.mgrid[0:X,0:Y]-(X-1)/2))[None,...,None]
    f=f*np.clip((X/2-r)/2.2,0,1)                               # never flat against the edge of the box
    # Comes out of the burner tube: one cube wide at the tip, opening up like a trumpet.
    lvl=np.arange(H)[None,None,None]; f=f*np.clip(MOUTH+OPEN*lvl-r,0,1)
    f=f*np.clip((1-lvl/H)/.3,0,1)                              # nor against its lid
    on=f>THR
    # You only ever see the skin, so a cube takes the heat of the hottest gas around it.
    p=np.pad(f,((0,0),(1,1),(1,1),(1,1)),mode='edge'); hot=np.max([p[:,1+i:X+1+i,1+j:Y+1+j,1+k:H+1+k] for i in(-1,0,1) for j in(-1,0,1) for k in(-1,0,1)],0)
    heat=np.clip(.5*f+.64*hot-.30*h+.07+grain,0,1)
    c=np.select([heat>x for x in STEPS],list(range(len(STEPS))),len(STEPS))
    # A cube that touches nothing looks like a glitch.
    p=np.pad(on,((0,0),(1,1),(1,1),(1,1))); nb=[p[:,2:,1:-1,1:-1],p[:,:-2,1:-1,1:-1],p[:,1:-1,1:-1,2:],p[:,1:-1,1:-1,:-2],p[:,1:-1,2:,1:-1],p[:,1:-1,:-2,1:-1]]
    on&=sum(q.astype(int) for q in nb)>0
    p=np.pad(on,((0,0),(1,1),(1,1),(1,1))); nb=[p[:,2:,1:-1,1:-1],p[:,:-2,1:-1,1:-1],p[:,1:-1,1:-1,2:],p[:,1:-1,1:-1,:-2],p[:,1:-1,2:,1:-1],p[:,1:-1,:-2,1:-1]]
    mask=sum((~q).astype(int)<<i for i,q in enumerate(nb))      # faces: +x -x up down +z -z
    tops=[np.nonzero(o.any((0,1)))[0].max()+1 for o in on]     # how high it really reaches
    return on,c,mask,H,int(np.quantile(tops,.85))
THR=.10; OPEN=.5
def pack(m,side):
    on,c,mask,H,high=m; b=struct.pack('>BBB',on.shape[0],side,high)
    for k in range(on.shape[0]):
        x,y,z=np.nonzero(on[k]&(mask[k]>0)); b+=struct.pack('>H',len(x))+np.stack([x,z,y,c[k][x,y,z],mask[k][x,y,z]],1).astype(np.uint8).tobytes()
    return b
if __name__=='__main__':
    B,S,C,O=sys.argv[1:5]
    # near, middle, far for each fire
    sets=[(B,7.5,.115,27),(B,7.5,.17,19),(B,7.5,.34,9),(S,4.2,.095,19),(S,4.2,.14,13),(S,4.2,.28,7),(C,5.2,.105,23),(C,5.2,.16,15),(C,5.2,.32,7)]
    ms=[build(*q) for q in sets]
    raw=struct.pack('>4sBB',b'VOXF',len(ms),len(PAL))+b''.join(bytes(p) for p in PAL)+b''.join(pack(m,q[3]) for m,q in zip(ms,sets))
    open(O,'wb').write(gzip.compress(raw,9,mtime=0))
    pop=np.array([bin(v).count('1') for v in range(64)])
    for q,m in zip(sets,ms): on,c,mask,H,high=m; print(q[0],q[2],'cubes',int(on.sum()/len(on)),'faces',int(pop[mask][on].sum()/len(on)),'high',high,'of',H,'widest',max(np.ptp(np.nonzero(o.any((1,2)))[0])+1 for o in on),'of',q[3])
    import os; print(os.path.getsize(O),'bytes')
    if '--look' in sys.argv:
        from PIL import Image
        w=Image.new('RGB',(7*230,1350),(40,50,78))
        for row,(m,k) in enumerate(((ms[0],7),(ms[3],10),(ms[6],9))):
            on,c,_,H,_=m
            for j in range(7):
                i=j*8; im=np.zeros((H,on.shape[1],3),np.uint8)+np.array([40,50,78],np.uint8)
                for x in range(on.shape[1]):
                    for z in range(H):
                        d=np.nonzero(on[i,x,:,z])[0]
                        if len(d): im[H-1-z,x]=np.array(PAL[c[i,x,d[0],z]])
                p=Image.fromarray(im).resize((on.shape[1]*k,H*k),0); w.paste(p,(j*230,row*450+450-p.height))
        w.save('vox.png')
