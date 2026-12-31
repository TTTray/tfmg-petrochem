# try.sh NAME BUILD LATE CHECK WAIT: a new copy of the fresh world in the pack server; BUILD, then LATE, WAIT seconds, then CHECK. Deletes nothing, saves nothing back.
set -- "$1" "$(realpath "$2")" "$(realpath "$3")" "$(realpath "$4")" "$5"
cd ~/.cache/petro-packlive || exit 1
[ -e "$1" ] && { echo "$1 is there already"; exit 1; }
cp -r --reflink=auto ${FROM:-~/Games/petro-test/world-fresh} "$1"; I=in-$1; mkfifo $I; R=run-$1.log; : > $R
sleep 600 > $I & w=$!
nice -n 10 ~/.local/jdks/jdk-21.0.13.1+2/bin/java @user_jvm_args.txt @$(ls libraries/net/neoforged/neoforge/*/unix_args.txt) nogui --world "$1" > $R 2>&1 < $I & p=$!
for i in $(seq 90); do grep -aq "Done (" $R && break; sleep 1; done; echo "up after $i s"
grep -a '^forceload' "$2" > $I; sleep 8; grep -av '^forceload' "$2" > $I; sleep 4; cat "$3" > $I; sleep $5; cat "$4" > $I; sleep 4; echo stop > $I
for i in $(seq 25); do kill -0 $p 2>/dev/null || break; sleep 1; done; kill -9 $p 2>/dev/null; kill $w 2>/dev/null
grep -aE '\[shots\]|\[tw\]|TEST|Unknown|Incorrect|FAILED|Sprint|has the following|MISSING|Exception|filled|Could not' $R | sed 's/^.*\]: //' | cut -c1-260 | tail -${N:-40}
