cd ~/.cache/petro-skydive
date +%s.%N > rec/t0; nice -n 5 ffmpeg -y -loglevel error -f x11grab -framerate 30 -video_size 1920x1080 -draw_mouse 0 -i :77 -t 600 -c:v libx264 -preset veryfast -crf 21 -pix_fmt yuv420p rec/station1.mkv < /dev/null & f=$!
PER=50 LIMIT=95 MAXS=365 OPINION=1 python3 -u walk.py 1 > walk1.log 2>&1
sleep 2; kill -INT $f; wait $f
