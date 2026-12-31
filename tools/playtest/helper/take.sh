#!/bin/bash
# take.sh BRANCH : merges an agent's branch into Claude's folder; generated files take their side and are made anew afterwards
cd ~/Documents/Codex/TFMG/tfmg-claude || exit 1
N="$(git log -1 --format=%an b73847a6)"; M="$(git log -1 --format=%ae b73847a6)"
git -c user.name="$N" -c user.email="$M" merge --no-edit $1 > /tmp/claude-1000/merge.log 2>&1; tail -1 /tmp/claude-1000/merge.log
L=/tmp/claude-1000/unmerged.txt; git diff --name-only --diff-filter=U | grep -aE '^(art/|src/main/resources/|docs/wiki/)' > $L
[ -s $L ] && { git checkout -q --theirs --pathspec-from-file=$L; git add --pathspec-from-file=$L; }
echo "by hand:"; git diff --name-only --diff-filter=U
