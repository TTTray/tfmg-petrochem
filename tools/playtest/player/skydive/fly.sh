#!/bin/bash
# fly.sh start NAME SECONDS | say "text" | log [n] | stop : a Skydive session that sees and steers only the hidden screen :77
S=~/.cache/petro-skydive; B=~/Apps/freefall/freefall-v0.27.0-linux-x86_64; T=$S/$(cat $S/.now 2>/dev/null)
case $1 in
start) [ -S /tmp/.X11-unix/X77 ] || { echo "no hidden screen"; exit 1; }; [ -f $S/.pid ] && kill -0 $(cat $S/.pid) 2>/dev/null && { echo "one is running"; exit 1; }
  echo $2 > $S/.now; T=$S/$2; rm -f $S/in; mkfifo $S/in; ( exec 7<>$S/in; exec sleep $(( $3 + 20 )) ) & 
  env -i HOME=$HOME PATH=$B:/usr/bin LANG=C.UTF-8 DISPLAY=:77 XDG_SESSION_TYPE=x11 CODEX_HOME=$HOME/Apps/freefall/no-codex setsid $B/freefall --mode linux --interactive --no-mic --no-wake-word --no-overlay --no-task-memory --no-auto-update --reasoning-effort ${EFFORT:-low} --timeout $3 --context "$(cat $S/context.txt)" --trace $T.jsonl < $S/in > $T.log 2>&1 & echo $! > $S/.pid
  date +%s > $S/.t0; for i in $(seq 40); do command grep -aq READY $T.log 2>/dev/null && break; sleep .25; done; tail -n 15 $T.log | cut -c1-300;;
say) echo "$2" > $S/in;;
log) tail -n ${2:-30} $T.log | cut -c1-400;;
stop) echo /quit > $S/in; sleep 1; kill $(cat $S/.pid) 2>/dev/null; echo "used $(( $(date +%s) - $(cat $S/.t0) )) s";;
esac
