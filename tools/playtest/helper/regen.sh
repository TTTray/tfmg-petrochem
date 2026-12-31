#!/bin/bash
# all generated files anew, in the order they need: regen.sh TREE
T=~/.cache/petro-agents/tmp; cd ~/.cache/petro-agents/${1:-main} || exit 1
for t in plant_models tower_models shapes scenes content gen_data; do python3 tools/$t.py >/dev/null 2>$T/gen-$t.err || { echo "$t failed"; tail -4 $T/gen-$t.err; }; done; git status --short | wc -l
