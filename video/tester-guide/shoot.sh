#!/bin/bash
# Shoots every take of the tester video into /tmp/vid/takes. Usage: VMOD=... shoot.sh
export DISPLAY=:99
D=/tmp/drv/d.py
T=/tmp/vid/takes
rec() { ffmpeg -hide_banner -loglevel error -y -f x11grab -draw_mouse 1 -framerate 30 -video_size 1920x1080 -i :99 -c:v libx264 -preset veryfast -crf 16 -pix_fmt yuv420p "$T/$1.mp4" </dev/null & RECPID=$!; sleep 0.8; }
stop() { sleep 0.5; kill -INT $RECPID; wait $RECPID 2>/dev/null; echo "take $(basename $T/$1) done"; }
pos() { $D "piece $1" | sed -n 2p | cut -d' ' -f1,2; }
scr() { $D "scr $1 $2" | sed -n 2p; }
inarea() { $D pieces | grep -E "\| Area $1( |$)" | head -1 | cut -d'|' -f2 | xargs; }
q() { $D "$@" > /dev/null; }
activate() { local P=$(pos "d'Erlon"); q "xy $P" "wait 900" "xy $P" "wait 1500"; $D "click =Tactical Action: activate d'Erlon" | grep -q notfound && q "click Activate d'Erlon"; q "wait 1800"; }

/tmp/drv/launch.sh "$VMOD"; for i in $(seq 1 60); do sleep 1; $D list 2>/dev/null | grep -q "Start new game offline" && break; done
q "bounds Waterloo 200|0|0|1920|1080" "wait 1500" "move 1300 650 10"

# --- s03a: the wizard, choosing Solitaire
rec s03a
q "hover Start new game offline" "wait 900" "click =Next >" "wait 900" "xy 1100 340" "type Tester" "xy 1100 362" "type test" "xy 1100 385" "type test" "wait 400" "click =Next >" "wait 1200" "xy 1078 347" "wait 700" "key END" "wait 500" "key ENTER" "wait 1200" "click =Finish" "wait 6500" "click =No" "wait 1200"
stop s03a

# --- s01: the welcome window
rec s01
q "move 900 450 900" "wait 1500" "move 1000 560 1500" "wait 1200" "wheel 3" "wait 1500" "move 820 700 1500" "wait 1500" "wheel 3" "wait 2000" "move 1100 620 1500" "wait 1500" "wheel -6" "wait 1500"
stop s01
q "click =Close" "wait 800"

# --- s03b: rules enforced or free play
rec s03b
q "hover =Rules enforced: deploy the armies" "wait 1800" "hover =Free play: deploy the armies" "wait 1800" "click =Rules enforced: deploy the armies" "wait 3500" "move 900 700 1200" "wait 1500"
stop s03b
q "drag 960 994 960 905 300" "wait 800"

# --- s04: beginner help, What next?, the Tutorial
rec s04
q "move 300 108 800" "move 1400 108 2200" "move 300 125 600" "move 1400 125 1800" "move 300 155 600" "move 1100 155 1500" "wait 400" "menu =Waterloo 200>What next?" "wait 1200" "move 700 1060 900" "wait 2000" "click =Waterloo 200" "wait 600" "hover Tutorial: play a first turn" "wait 2000" "esc" "wait 600"
stop s04

# --- s02: version in About, the Help menu
rec s02a
q "menu Help>About Waterloo 200" "wait 1200" "move 700 712 900" "move 1150 712 1600" "wait 2500" "click =Close" "wait 600" "click =Help" "wait 500" "hover How to use this module" "wait 1300" "hover =Rules" "wait 2200" "esc" "esc" "wait 500"
stop s02a

# --- s05: views, zoom, Area panel
rec s05
q "menu =Waterloo 200>=View>Standing, perspective" "wait 2200" "menu =Waterloo 200>=View>From the Allied side" "wait 2200" "menu =Waterloo 200>=View>From the side I play" "wait 300" "menu =Waterloo 200>=View>=Flat" "wait 800"
q "move 960 560 500" "wheel -4 ctrl" "wait 600" "wheel 4 ctrl" "wait 400"
P=$(scr 2952 1234); q "move $P 800" "wait 3000"
stop s05

# --- s06a: a Tactical Action, a move, an illegal drop
q "move 1300 600 300" "zoom 0.7" "centerxy 2650 1480" "wait 800"
A=$(inarea 58); echo "unit in 58: $A"
rec s06a
activate; q "click =Start the Movement Phase" "wait 1200"
P=$(pos "$A"); q "xy $P" "wait 2200"; P=$(scr 2952 1250); q "xy $P" "wait 2000"
P=$(pos "$A"); Q=$(scr 2308 1290); q "drag $P $Q 1800" "wait 1500" "move 600 210 1200" "wait 2500"
stop s06a

# --- s07: taking it back
rec s07
P=$(pos "$A"); q "xy $P" "wait 900" "click Take the move back" "wait 2000" "click =Back to the start of this Impulse" "wait 2200"
activate; q "click Take back d'Erlon's activation" "wait 2200"
$D list | grep -q "Undo the last action" && q "hover Undo the last action" "wait 2000"
q "hover Switch to free play" "wait 2500"
stop s07
$D list | grep -o "JButton.*" | sed -n '1,12p' > $T/s07-buttons.txt

# set up the battle again, off camera
activate; $D "click =Start the Movement Phase" | grep -q notfound && echo "WARN no start movement"; q "wait 1000"
P=$(pos "$A"); q "xy $P" "wait 1200"; P=$(scr 2952 1250); q "xy $P" "wait 1500"

# --- s06b: the Battle
rec s06b
q "click =Resolve a Battle..." "wait 1800" "click =OK" "wait 2500" "move 600 1000 1000" "wait 2500" "click Choose which units take the hits" "wait 2500" "click =OK" "wait 1800" "click Choose which units take the hits" "wait 2500" "click =OK" "wait 2500"
stop s06b
q "click =End the Impulse" "wait 1500"

# --- s08: the bot
rec s08
q "menu =Waterloo 200>Bot (solitaire>=The bot plays the Allies" "wait 7000" "move 700 1000 1000" "wait 2000" "click =Pause the bot" "wait 1800" "click =Bot: one step" "wait 3000" "click =Resume the bot" "wait 5000"
stop s08
$D list | grep -q "=Pause the bot" ; q "click =Pause the bot" "wait 1000"

# --- s09: logs and a comment
read VX VY VW VH <<< "$($D view | sed -n 2p)"
rec s09
L=$($D "chatfind This game is logged to" | sed -n 2p); set -- $L; q "wait 500" "move $1 $2 900" "move $(( $1 + 1000 )) $2 2200" "wait 2000"
CB_X=$((VX + VW - 26)); CB_Y=$((VY + 168)); q "xy $CB_X $CB_Y" "wait 1500" "type The bot left Napoleon alone here" "wait 800" "key ENTER" "wait 1500" "move 400 1060 900" "wait 2500"
stop s09

# --- s10: Help > Report an issue or request (cancelled, never sent)
rec s10
q "menu Help>Report an issue or request" "wait 1800" "xy 1236 365" "wait 700" "key DOWN" "key DOWN" "key DOWN" "wait 400" "key ENTER" "wait 900" "xy 960 455" "type The Allied bot moved a unit one step from elimination into the front line." "wait 1200" "move 900 548 800" "wait 1500" "hover Attach this game's logs" "wait 2500" "move 900 667 800" "wait 1500" "hover =Send" "wait 1800" "click =Cancel" "wait 600"
stop s10

# --- s11: the bot playing on, standing view
q "menu =Waterloo 200>=View>Standing, perspective" "wait 2000"
rec s11
q "click =Resume the bot" "move 1200 600 1500" "wait 7000"
stop s11
q "click =Pause the bot" "wait 1500"

# --- s10b: closing the game offers a test report (not sent)
rec s10b
q "menu =File>=Close Game" "wait 1500" "bounds Waterloo 200|0|0|1920|1080" "wait 1200"
q "click A summary, or anything more" "wait 300"
Y=$($D "hover A summary, or anything more" | sed -n 2p | sed 's/.*y=\([0-9]*\).*/\1/'); q "xy 960 $((Y + 50))" "type A good game. The Allied bot defended Papelotte well." "wait 1500" "hover =Send the report" "wait 2200" "click =Don't send" "wait 1200"
stop s10b
echo shoot done
