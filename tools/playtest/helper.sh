#!/bin/bash
# Build only a disposable private world editor. Never distribute its JAR.
set -euo pipefail
cd "$(dirname "$0")"
P=$(realpath ../..)
H=$(realpath "$P/../development")
T="$H/lab/helper"
export T
J=src/main/java/dev/trey/tfmgpetro
test -d "$H/world-tools/$J"
mkdir -p "$T/run"
cp -r "$H/world-tools/src" "$T/"
cp -r "$P"/{gradle,gradlew,settings.gradle,build.gradle,gradle.properties} "$T/"
rsync -a "$H/dependencies/" "$T/run/mods/"
rsync -a --delete --exclude TestWorld.java --exclude /main/java/dev/trey/tfmgpetro/Live.java --exclude LiveUnits.java --exclude Fuzz.java --exclude LiveShips.java --exclude LiveValves.java --exclude LivePower.java --exclude LiveDrive.java --exclude LiveVolts.java --exclude LivePlant.java --exclude LiveCode.java --exclude LiveDrill.java --exclude TwClient.java $P/src/ $T/src/
python3 - <<'P'
import os,re
r=os.path.expanduser(os.environ["T"]+"/src/main/java/dev/trey/tfmgpetro/")
def e(f,*p):
    s=open(r+f).read()
    for a,b in p:
        assert a in s,(f,a); s=s.replace(a,b,1)
    open(r+f,"w").write(s)
e("unit/UnitBlockEntity.java",("    String look()","    public String look()"),("    Component lacks()","    public Component lacks()"))
e("unit/TowerBlockEntity.java",("    Component lacks()","    public Component lacks()"))
e("unit/TowerBlock.java",("        static void look(Level level","        public static void look(Level level"))
s=open(r+"TfmgPetro.java").read(); i=s.index("        modBus.addListener(") if "        NeoForge.EVENT_BUS.addListener(" not in s else s.index("        NeoForge.EVENT_BUS.addListener("); s=s[:i]+"        NeoForge.EVENT_BUS.addListener(TestWorld::commands);\n        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) dev.trey.tfmgpetro.client.TwClient.init();\n"+s[i:]; open(r+"TfmgPetro.java","w").write(s)
P
sed -i 's/^    float load() { return load; }/    public String status2() { return String.format("load %.0f a turn, turns %.0f, capacity %,.0f, stress %,.0f, spare %,.0f", load, turns(), capacity, stress, spare()); }\n    float load() { return load; }/' $T/src/main/java/dev/trey/tfmgpetro/unit/ShaftBlockEntity.java
cp DemoRoom.java "$T/$J/dcs/"
sed -i '/switch (a\[0\]) {/a\            case "room" -> dev.trey.tfmgpetro.dcs.DemoRoom.build(l);\n            case "roomcheck" -> dev.trey.tfmgpetro.dcs.DemoRoom.check(l);' "$T/$J/TestWorld.java"
cd "$T"
sh gradlew jar --offline --no-daemon
