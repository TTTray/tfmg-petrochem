# fixworld.sh NAME FILE: a copy of world-fresh in the pack server, runs FILE, saves. The copy stays under NAME; nothing is put back.
set -- "$1" "$(realpath "$2")"
cd ~/.cache/petro-packlive || exit 1; [ -e "$1" ] && { echo "$1 is there already"; exit 1; }
cp -r --reflink=auto ~/Games/petro-test/world-fresh "$1"; [ -p in ] || mkfifo in; : > run.log; sleep 300 > in & w=$!
nice -n 10 ~/.local/jdks/jdk-21.0.13.1+2/bin/java @user_jvm_args.txt @$(ls libraries/net/neoforged/neoforge/*/unix_args.txt) nogui --world "$1" > run.log 2>&1 < in & p=$!
for i in $(seq 80); do grep -aq "Failed to initialize\|Crash report" run.log && { echo "server did not start"; kill $p $w; exit 1; }; grep -aq "Done (" run.log && break; sleep 1; done; echo "up after $i s"
grep -a '^forceload add' "$2" > in; sleep 6; grep -av '^forceload' "$2" > in; sleep 3; grep -a '^forceload remove' "$2" > in; echo "save-all flush" > in
for i in $(seq 20); do grep -aq "Saved the game" run.log && break; sleep 1; done; echo stop > in
for i in $(seq 20); do kill -0 $p 2>/dev/null || break; sleep 1; done; kill $p $w 2>/dev/null
grep -aE 'GONE|FINE|filled|Saved the|Unknown or|Incorrect|No blocks' run.log | sed 's/^.*\]: //' | cut -c1-140
