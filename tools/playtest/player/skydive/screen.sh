#!/bin/bash
# screen.sh start | end : the test game alone on a hidden X screen (:77) that Skydive may see and steer. Nothing of the real desktop is on it.
S=~/.cache/petro-skydive; V=~/.cache/petro-tw-view; B=$V/box
case $1 in
inner) # runs inside headless gamescope
  export WAYLAND_DISPLAY=$GAMESCOPE_WAYLAND_DISPLAY
  Xwayland :77 -geometry 1920x1080 -noreset -nolisten tcp > $S/xwayland.log 2>&1 & x=$!
  for i in $(seq 50); do [ -S /tmp/.X11-unix/X77 ] && break; sleep 0.2; done
  env -u WAYLAND_DISPLAY -u GAMESCOPE_WAYLAND_DISPLAY -u DBUS_SESSION_BUS_ADDRESS DISPLAY=:77 XDG_SESSION_TYPE=x11 XDG_CURRENT_DESKTOP= PETRO_DIR=$V/game PETRO_EXTRA="-Xms2G -Xmx6G -Dtw.box=$B -Dtw.out=$S -Dtw.point=true" nice -n 5 ~/Games/petro-test/start.sh > $V/run.log 2>&1
  kill $x;;
start) mkdir -p $B; for p in $(pgrep java); do [ "$(readlink /proc/$p/cwd)" = "$V/game" ] && { echo "already running"; exit 1; }; done
  find $B -maxdepth 1 -name '*.txt' -delete
  find $V/game/mods -maxdepth 1 \( -name 'tfmg-petrochem*' -o -name 'ports-and-freight*' \) -delete
  cp ~/.cache/petro-tw/build/libs/tfmg-petrochem-${VER:-0.8.63}.jar $V/game/mods/
  rm -rf $V/game/saves; [ -z "$WORLD" ] || { mkdir -p $V/game/saves; cp -r --reflink=auto "$WORLD" "$V/game/saves/Petro test"; }
  # a point N pixels from the middle turns the view just so far: what is clicked is what is aimed at (FOV 70, 1080 high)
  sed -i 's/^pauseOnLostFocus.*/pauseOnLostFocus:false/;s/^renderDistance.*/renderDistance:12/;s/^fullscreen:.*/fullscreen:false/;s/^guiScale.*/guiScale:3/;s/^soundCategory_master.*/soundCategory_master:0.0/;s/^maxFps.*/maxFps:60/;s/^rawMouseInput.*/rawMouseInput:false/;s/^mouseSensitivity.*/mouseSensitivity:0.326/;s/^fov:.*/fov:0.0/;s/^overrideWidth.*/overrideWidth:1920/;s/^overrideHeight.*/overrideHeight:1080/' $V/game/options.txt
  : > $V/run.log; setsid gamescope --backend headless --expose-wayland -W 1920 -H 1080 -- bash $S/screen.sh inner > $S/gamescope.log 2>&1 < /dev/null &
  for i in $(seq 110); do sleep 1; command grep -aqE '\[tw\] READY|Crash report saved' $V/run.log && break; done; echo "after $i s"; command grep -aE 'Crash report saved|\[tw\] READY' $V/run.log | cut -c1-120
  export DISPLAY=:77; W=$(xdotool search --name Minecraft | tail -1); xdotool windowsize $W 1920 1080 windowmove $W 0 0 windowfocus $W;;
end) echo quit > $B/z.txt; sleep 6; for p in $(pgrep java); do [ "$(readlink /proc/$p/cwd)" = "$V/game" ] && { kill $p; sleep 8; kill -9 $p 2>/dev/null; }; done;;
esac
