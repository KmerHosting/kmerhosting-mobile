#!/bin/sh
# Usage: tools/workbench/run.sh 2.1,2.4 [l|d|ld]   draws these screens next to the approved ones, in out/.
#        tools/workbench/run.sh all                 every screen that has a scene.
#        tools/workbench/run.sh test                unit tests of the shared part.
# Three builds at most run at the same time on one machine.
set -e
cd "$(dirname "$0")"
for i in $(seq 1 600); do
  for slot in 1 2 3; do
    exec 9>"/tmp/kh-workbench-$slot.lock"
    if flock -n 9; then
      # The lock stays with this script; the Gradle daemon must not inherit it.
      if [ "$1" = test ]; then gradle -q --console=plain test 9>&-; else gradle -q --console=plain run --args="${1:-all} ${2:-ld}" 9>&-; fi
      exit $?
    fi
  done
  sleep 2
done
echo "No free slot" >&2
exit 1
