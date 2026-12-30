#!/bin/bash
# play.sh NAME : runs the orders in NAME.txt (this folder) in the open game, then puts the screen into NAME.png and prints what happened
D=~/.cache/petro-codex-play; V=~/.cache/petro-tw-view; R=$V/run.log; n=$(wc -l < $R); k=cx$RANDOM
grep -aE '^(srv|srvfile|tw|quit|rec|stop|lapse|size|ponder)\b' $D/$1.txt && { echo "not allowed: only what a player can do"; exit 1; }
{ sed -E 's/^motor256 (\S+ \S+ \S+) (\S+)$/srv setblock \1 air\nsrv setblock \1 create:creative_motor[facing=\2]{ScrollValue:256}/' $D/$1.txt; echo; echo "w 6"; echo "shot codex_$1"; echo "w 8"; echo "done $k"; } > $D/.now; cp $D/.now $V/box/.$k.txt; mv $V/box/.$k.txt $V/box/$(date +%s%N).txt
for i in $(seq 110); do grep -aq "DONE done $k " $R && break; sleep 0.5; done; sleep 0.7
cp $V/game/screenshots/codex_$1.png $D/$1.png 2>/dev/null; tail -n +$n $R | grep -a '\[tw\]' | grep -av 'DONE\|shot ' | sed 's/.*\[tw\] //' | cut -c1-220 | tail -40
