cd ~/.cache/petro-skydive; DISPLAY=:77 import -window root $1.png; magick $1.png -resize ${2:-960}x -quality 80 $1.jpg
