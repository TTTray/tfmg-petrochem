import json,subprocess,textwrap,os
from concurrent.futures import ThreadPoolExecutor
first,L,S=json.load(open("cues.json")); F="/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
rep=L[:9]; th=[t for _,t in L[9:]]; jobs=[]
def text(name,s,w): open(name,"w").write("\n".join(textwrap.wrap(s,w))); return name
def dt(f,y,size,col="white"): return f"drawtext=fontfile={F}:textfile={f}:x=(w-text_w)/2:y={y}:fontsize={size}:fontcolor={col}:box=1:boxcolor=black@0.65:boxborderw=18:line_spacing=10"
start=first+0.3
for i,(t,s) in enumerate(rep):
    top=dt(text(f"a{i}.txt",f"STEP {i+1}: {S[i]}",70),40,40,"yellow")
    bot=dt(text(f"b{i}.txt",s.replace("PROBLEM: ","Skydive: "),72),"h-text_h-110",34)
    d=t+0.3-start; hold=max(4.5,len(s)/22)
    jobs.append((f"s{i:02d}.mp4",start,d,f"tpad=stop_mode=clone:stop_duration={hold},{top},{bot}:enable='gte(t,{d:.2f})'")); start=t+0.3
for j,s in enumerate(th):
    top=dt(text("c.txt","What Skydive thinks of it",70),40,44,"yellow"); bot=dt(text(f"d{j}.txt","“"+s+"”",60),"(h-text_h)/2",42)
    jobs.append((f"t{j:02d}.mp4",start,0.3,f"tpad=stop_mode=clone:stop_duration=6,{top},{bot}"))
def run(j):
    n,s,d,f=j; subprocess.run(["nice","-n","5","ffmpeg","-y","-loglevel","error","-ss",f"{s:.2f}","-t",f"{d:.2f}","-i","station1.mkv","-vf",f+",format=yuv420p","-r","30","-c:v","libx264","-preset","fast","-crf","22",n],check=True)
with ThreadPoolExecutor(3) as p: list(p.map(run,jobs))
open("l.txt","w").write("".join(f"file '{j[0]}'\n" for j in jobs))
subprocess.run("ffmpeg -y -loglevel error -f concat -safe 0 -i l.txt -c copy -movflags +faststart station-1-skydive.mp4",shell=True,check=True)
