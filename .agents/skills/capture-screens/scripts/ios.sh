# usage: source ios.sh <UDID>
U=$1

retry() {
  for i in $(seq 20); do
    out=$("$@" --udid $U 2>&1) && return 0
    echo "$out" | grep -q "refused" || { echo "STOP: $out"; return 1; }
    sleep 0.5
  done
  echo "GAVE UP: $*"
  return 1
}

tp() { retry axe tap -x $1 -y $2; }
tl() { retry axe tap --label "$1"; }
ty() { retry axe type "$1" --layout us; }
bs() { for i in $(seq $1); do retry axe key 42 || return; done; }

walk_ui() {
  axe describe-ui --udid $U | python3 -c "
import json, sys
def walk(n):
    $1
    for c in n.get('children', []): walk(c)
d = json.load(sys.stdin)
for n in (d if isinstance(d, list) else [d]): walk(n)
"
}

fields() { walk_ui "if n.get('role') in ('AXTextArea', 'AXTextField'): print(n.get('AXLabel'), repr(n.get('AXValue')), int(n['frame']['y']))"; }
els() { walk_ui "l = n.get('AXLabel') or n.get('AXValue'); f = n.get('frame', {}); l and print(n.get('role'), repr(l), int(f.get('x', 0) + f.get('width', 0) / 2), int(f.get('y', 0) + f.get('height', 0) / 2))"; }
