import json,os
P=lambda *a:[(i if ":" in i.split("[")[0] else "tfmgpetro:"+i) for i in a]
kits={ # station.step -> added to the bar when that step starts; "N" = at the start
"3":P("steel_main 64","creative_pump 4","create:creative_motor 2","create:fluid_pipe 32"),
"4.1":P("chiller","drum 2","compressor","control_panel","create:creative_motor"),
"4.2":P("heat_exchanger","drum 2","tube_bundle 2"),
"4.3":P("cooling_tower","tower_shell 128","industrial_fan","packing 4","tower_hatch"),
"4.4":P("big_cabin_furnace","tower_shell 192","burner 5","tube_bundle 5","tower_hatch"),
"4.5":P("create:shaft 8","create:creative_motor 2"),
"7":P("control_computer","tank_level_gauge 4"),
"8":P("powergrid:wire 64","powergrid:insulated_copper_wire 64","powergrid:wire_cutter"),
"10":["minecraft:red_dye 8"],
"11":P("creative_pump 2","pipeline 320","pipeline_terminal 4","big_pump 2","create:creative_motor 3"),
"12":P("drill_stem 64","wellhead 2"),
"14":P("steel_main 128","amine_solution_bucket","ethylene_glycol_bucket"),
"15":P("large_pump 2","create:creative_motor 2","steel_main 64"),
"17":P("cable_tray 8","power_duct 32","power_cable 64","high_pole 4","pole_lamp 2"),
"18.5":P("cabin_furnace","tower_shell 128","burner 4","tube_bundle 3","tower_hatch 2","create:creative_motor 2"),
"19":['minecraft:bow[enchantments={levels:{"minecraft:flame":1}}]',"minecraft:arrow 64"]+P("creative_pump 2","tfmg:heavy_plate 16")}
hints={"8.3":"Hold the plain wire, right click the red terminal of one motor, then the red terminal of the next.","19.4":"","11.5":"You may fly.","12.1":"Hold w at the ladder and look up to climb."}
d=os.path.expanduser("~/.cache/petro-skydive/"); json.dump(kits,open(d+"kits.json","w")); json.dump(hints,open(d+"hints.json","w"))
import re
src=open(os.path.expanduser("~/Documents/Codex/TFMG/tfmg-claude/src/main/resources/assets/tfmgpetro/lang/en_us.json")).read()
for k,v in kits.items():
    for i in v:
        n=i.split()[0]
        if n.startswith("tfmgpetro:") and f'.{n.replace(":",".")}"' not in src: print("unknown",k,n)
