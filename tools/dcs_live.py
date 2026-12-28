#!/usr/bin/env python3
"""The other end of the live link of a control room (SETUP page, "Live link").

dcs_live.py WORLD                      which plants have a link
dcs_live.py WORLD CODE show            readings, alarms, what runs
dcs_live.py WORLD CODE watch [SECONDS] [TAG ...]   how readings change
dcs_live.py WORLD CODE do "set M-1 128" "start Start up" ...
dcs_live.py WORLD CODE program         print the program
dcs_live.py WORLD CODE load FILE       load another, says what is wrong with it
dcs_live.py WORLD CODE log             the last forty lines of the log
"""
import json, os, sys, time
from pathlib import Path


def status(d): return json.loads((d / "status.json").read_text())


def put(d, name, text):
    (d / (name + ".tmp")).write_text(text); os.replace(d / (name + ".tmp"), d / name)


def value(x):
    v = x["values"]; first = next(iter(v), None)
    return "no signal" if x.get("noSignal") else " ".join(f"{k}={n:g}" for k, n in v.items() if n or k in (first, "on"))


def age(s): return time.time() - s["time"] / 1000


def show(s):
    if age(s) > 5: print(f"!! the game last wrote {age(s):.0f} s ago")
    print(f"{s['name']} ({s['code']}), program {s['program']}, program file {s['programFile']}")
    if s.get("emergencyStop") is not None: print("EMERGENCY STOP:", s["emergencyStop"])
    for t, x in s["devices"].items():
        print(f"  {t:12} {x['kind']:9} {value(x)}" + (f"  [{x['contents']}]" if "contents" in x else "") + ("  MANUAL" if x.get("manual") else "") + (f"  blocked: {x['blocked']}" if "blocked" in x else ""))
    for a in s["alarms"]: print("  ALARM" if a["active"] else "  over ", a["priority"], a["text"])
    for q in s["sequences"]: print("  sequence", q)


def orders(d, lines):
    done = d / "done.txt"; had = done.stat().st_size if done.exists() else 0
    for _ in range(50):  # somebody else's orders first
        if not (d / "do.txt").exists(): break
        time.sleep(.1)
    put(d, "do.txt", "\n".join(lines) + "\n")
    for _ in range(80):
        time.sleep(.1)
        if done.exists() and done.stat().st_size != had and not (d / "do.txt").exists():
            text = done.read_bytes(); return text[had if len(text) > had else 0:].decode().strip()
    return "no answer: is the game running, and the link on?"


def load(d, text):
    put(d, "program.txt", text)
    for _ in range(40):
        time.sleep(.1); s = status(d)
        if s["time"] / 1000 > (d / "program.txt").stat().st_mtime + 1.1: break
    s = status(d); return f"{s['programFile']}, {s['program']}"


def main(a):
    if len(a) < 1: return print(__doc__)
    live = Path(a[0]).expanduser() / "tfmgpetro/live"
    if len(a) < 2:
        for d in sorted(live.glob("*/status.json")): s = json.loads(d.read_text()); print(s["code"], s["name"], f"{len(s['devices'])} devices", "live" if age(s) < 5 else f"last seen {age(s):.0f} s ago")
        return
    d = live / a[1]; verb = a[2] if len(a) > 2 else "show"
    if verb == "show": show(status(d))
    elif verb == "do": print(orders(d, a[3:]))
    elif verb == "program": print((d / "program.txt").read_text())
    elif verb == "load": print(load(d, Path(a[3]).read_text()))
    elif verb == "log":
        for l in status(d)["log"]: t, _, w = l.partition(" "); print(time.strftime("%H:%M:%S", time.localtime(int(t) / 1000)), w)
    elif verb == "watch":
        until = time.time() + float(a[3] if len(a) > 3 else 10); last = {}; tags = [t.upper() for t in a[4:]]
        while time.time() < until:
            s = status(d)
            for t, x in s["devices"].items():
                if (not tags or t in tags) and last.get(t) != (v := value(x)): print(time.strftime("%H:%M:%S"), t, v); last[t] = v
            time.sleep(.5)
    else: print(__doc__)


if __name__ == "__main__": main(sys.argv[1:])
