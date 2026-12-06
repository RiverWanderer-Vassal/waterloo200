#!/bin/bash
pkill -f "out:/root/vassal" 2>/dev/null; sleep 1
export DISPLAY=:99
pgrep Xvfb >/dev/null || (Xvfb :99 -screen 0 1920x1080x24 >/tmp/vid/xvfb.log 2>&1 &)
sleep 1
rm -rf /tmp/vid/conf /tmp/vid/cache; rm -rf /Users/Tester; mkdir -p /tmp/vid/conf /tmp/vid/cache /Users/Tester/Documents
L=/root/vassal/VASSAL-3.8.4/lib
cd /tmp/vid && nohup java -Duser.home=/Users/Tester -DVASSAL.conf=/tmp/vid/conf -DVASSAL.cache=/tmp/vid/cache -Dawt.useSystemAAFontSettings=lcd -Dswing.aatext=true -cp "/tmp/drv/out:$L/*" Drive --standalone --load "${1:-/tmp/vid/Waterloo200.vmod}" > /tmp/vid/player.log 2>&1 &
