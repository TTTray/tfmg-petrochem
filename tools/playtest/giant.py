#!/usr/bin/env python3
"""Print commands for a fresh superflat stress world. Usage: giant.py [remove] [n]."""
import argparse
from collections import Counter
from math import isqrt
import sys

P = "tfmgpetro:"
TANK = "create:creative_fluid_tank"
TRUSS = "tfmg:steel_truss"
SIZE = 64
counts = Counter()


class Plant:
    def __init__(self, x, z):
        self.x, self.z = x, z
        self.used = {}
        self.commands = []

    def pos(self, x, y, z):
        return f"{self.x+x} {y} {self.z+z}"

    def claim(self, name, x, y, z, w=1, h=1, d=1):
        # Local boxes cannot cross the boundary, so adjacent plots are disjoint.
        assert 0 <= x < x+w <= SIZE and 0 <= z < z+d <= SIZE, (name, x, z)
        assert -61 <= y < y+h <= 320
        for i in range(x, x+w):
            for j in range(y, y+h):
                for k in range(z, z+d):
                    p = i, j, k
                    assert p not in self.used, (name, self.used[p], p)
                    self.used[p] = name

    def block(self, x, y, z, name, w=1, h=1, d=1):
        self.claim(name, x, y, z, w, h, d)
        start = self.pos(x, y, z)
        if w*h*d == 1:
            self.commands.append(f"setblock {start} {name}")
        else:
            end = self.pos(x+w-1, y+h-1, z+d-1)
            self.commands.append(f"fill {start} {end} {name}")

    def tw(self, cmd, x, y, z, *args):
        self.commands.append(" ".join(map(str, ("tw", cmd, self.pos(x,y,z), *args))))

    def pump(self, x, y, z, direction):
        self.block(x,y,z, P+f"creative_pump[facing={direction}]")

    def feed(self, x, y, z, fluid):
        self.block(x,y,z,TANK)
        self.tw("fluid",x,y,z,fluid,1000)

    def pipe(self, *points):
        names = (("west","east"), ("down","up"), ("north","south"))
        for i, (a,b) in enumerate(zip(points, points[1:])):
            axis, = [j for j in range(3) if a[j] != b[j]]
            step = 1 if b[axis] > a[axis] else -1
            for v in range(a[axis] + (step if i else 0), b[axis]+step, step):
                p = list(a)
                p[axis] = v
                self.claim("steel main", *p)
                self.tw("@unit steel 0", *p, names[axis][step > 0])

    def unit(self, kind, n, x, z, auto=True):
        # South-facing UnitKind width, depth, height and left edge.
        w,d,h,left = {
            "FURNACE": (3,3,11,0), "EXCHANGER": (5,3,3,-2),
            "COOLING": (4,5,7,0), "TRAIN": (5,5,5,0),
            "COLDBOX": (5,5,8,-2), "SEPARATOR": (5,3,4,-2)
        }[kind]
        # LiveUnits.plumb extends up to two cells out from each port.
        r = 2 if auto else 0
        self.claim(kind,x+left-r,-60,z-d+1-r,w*n+2*r,h+r,d+2*r)
        self.tw(f"@unit {kind} {n}",x,-60,z,"south")
        if auto:
            self.tw("plumb",x,-60,z)
        counts[kind] += 1
        if kind in ("FURNACE","COOLING","TRAIN","COLDBOX"):
            counts["motors"] += 1

    def cracking(self):
        # Station 18, translated to local coordinates. Keep the product
        # outlets draining indefinitely instead of filling finite buffers.
        self.unit("FURNACE",2,5,21,False)
        self.claim("drive",5,-60,22)
        self.tw("spin",5,-60,21)
        for y,fluid in [(-51,"tfmg:naphtha"),(-56,"minecraft:water")]:
            self.feed(3,y,20,fluid)
            self.pump(4,y,20,"east")
        self.feed(7,-60,17,"tfmg:diesel")
        self.pump(7,-60,18,"south")
        self.unit("EXCHANGER",1,20,21,False)
        self.claim("QUENCH",28,-60,17,5,20,5)
        self.tw("@unit QUENCH 6",28,-60,17,"south")
        counts["QUENCH"] += 1
        counts["motors"] += 1
        self.pump(11,-56,20,"east")
        self.pipe((12,-56,20),(13,-56,20),(13,-60,20),(13,-60,21),(17,-60,21))
        self.pump(11,-58,20,"east")
        self.block(12,-58,20,TANK)
        self.feed(19,-60,17,"minecraft:water")
        self.pump(19,-60,18,"south")
        self.pump(21,-57,20,"up")
        self.block(21,-56,20,TANK)
        self.pump(23,-60,21,"east")
        self.pipe((24,-60,21),(24,-60,14),(24,-59,14),(30,-59,14),(30,-59,16))
        self.feed(26,-57,19,"minecraft:water")
        self.pump(27,-57,19,"east")
        self.block(28,-60,16,"create:creative_motor[facing=south]{ScrollValue:256}")
        for y in (-59,-48):
            self.pump(33,y,19,"east")
            self.block(34,y,19,TANK)
        self.pump(30,-57,22,"south")
        self.block(30,-57,23,TANK)

    def rack(self):
        for x in range(2,63,10):
            for z in (37,45):
                self.block(x,-60,z,TRUSS,h=6)
            self.block(x,-54,37,TRUSS,d=9)
        for z,fluid in zip((38,40,42,44),("tfmg:diesel","minecraft:water","tfmg:naphtha","tfmg:gasoline")):
            self.feed(1,-53,z,fluid)
            self.pump(2,-53,z,"east")
            for x in (16,30,44,58):
                self.pipe((x-13,-53,z),(x-1,-53,z))
                self.pump(x,-53,z,"east")
            self.block(59,-53,z,TANK)
            counts["rack lines"] += 1

    def build(self):
        self.block(0,-61,0,"minecraft:smooth_stone",60,1,60)
        self.block(60,-61,0,"minecraft:gray_concrete",4,1,64)
        self.block(0,-61,60,"minecraft:gray_concrete",60,1,4)
        for i in range(0,60,5):
            for x,z,w,d in ((61,i,1,2),(i,61,2,1)):
                self.commands.append(f"fill {self.pos(x,-61,z)} {self.pos(x+w-1,-61,z+d-1)} minecraft:yellow_concrete")
        for i,(size,rings) in enumerate(((3,20),(4,26),(5,38),(3,23),(4,32),(5,44))):
            x = 3+10*i
            # runtower reaches three north and two on the other faces.
            self.claim("column",x-2,-60,1,size+4,rings+4,size+5)
            self.tw(f"@unit tower {size}",x,-60,4,rings,3,5,6,"head")
            self.tw("runtower",x,-60,4,P+"hot_crude_oil","minecraft:water")
            counts["columns"] += 1
            counts["motors"] += 1
        self.cracking()
        self.unit("FURNACE",3,39,21)
        for x in (52,58):
            self.block(x,-60,17,P+"flare_base[facing=south]")
            self.block(x,-59,17,P+"flare_stack",h=12)
            self.block(x,-47,17,P+"flare_cap")
            self.pump(x-1,-60,17,"east")
            self.feed(x-2,-60,17,"tfmg:lpg")
            counts["flares"] += 1
        for kind,n,x in (("COOLING",2,2),("COOLING",1,15),("TRAIN",1,24),
                         ("COLDBOX",1,36),("SEPARATOR",1,45),("SEPARATOR",1,55)):
            self.unit(kind,n,x,32)
        self.rack()
        for i,fluid in enumerate(("tfmg:crude_oil","tfmg:diesel","tfmg:gasoline","tfmg:naphtha",
                                  "minecraft:water","tfmg:lpg","tfmg:propane",P+"ethylene_glycol")):
            x = 2+7*i
            self.claim("steel tank",x,-60,49,5,5,5)
            self.tw("tank",x,-60,49,fluid,80)
            counts["steel tanks"] += 1
        for x in range(4,60,14):
            self.claim("pole",x-1,-60,57,3,6,3)
            self.tw("@w tall high_pole",x,-60,58,"south")
            counts["poles"] += 1
        for cmd in self.commands:
            assert len(cmd) < 32000
            print(cmd)


def main():
    parser = argparse.ArgumentParser(usage="%(prog)s [remove] [n]")
    parser.add_argument("n",type=int,nargs="?",default=4)
    remove = sys.argv[1:2] == ["remove"]
    n = parser.parse_args(sys.argv[2 if remove else 1:]).n
    if n < 1:
        parser.error("n must be positive")
    cols = isqrt(n-1)+1
    rows = (n+cols-1)//cols
    if cols*SIZE > 29999984:
        parser.error("grid exceeds world border")
    action = "remove" if remove else "add"
    for i in range(n):
        x,z = i%cols*SIZE, i//cols*SIZE
        print(f"forceload {action} {x} {z} {x+SIZE-1} {z+SIZE-1}")
    if not remove:
        for i in range(n):
            Plant(i%cols*SIZE,i//cols*SIZE).build()
        print(", ".join(f"{v} {k}" for k,v in counts.items()),file=sys.stderr)
        print(f"Stand at {cols*32-1} -60 {rows*32+3} facing north",file=sys.stderr)
    print(f"{cols*SIZE} x {rows*SIZE} bounds, {n*SIZE**2} blocks, {16*n} chunks",file=sys.stderr)


if __name__ == "__main__":
    main()
