#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
A=/mnt/app/eso/hmi/lsd; D=/mnt/persist/aacursor
echo "TOUCHPAD CURSOR v0.9"
[ "`grep -c '#AACURSOR' $A/lsd.sh`" = 3 ] && echo "Start-up lines: present" || echo "Start-up lines: absent"
[ -f $A/jars/AACursor.jar ] && echo "Program: installed, `wc -c < $A/jars/AACursor.jar | sed 's/ //g'` bytes" || echo "Program: absent"
if [ -f $D/spento ]; then echo "Cursor: OFF (`cat $D/spento`)"; else echo "Cursor: on"; fi
[ -f /tmp/aacursor-avvio.txt ] && { echo "This start:"; cat /tmp/aacursor-avvio.txt; } || echo "This start: without the cursor"
if [ -f $D/provato ]; then echo "Trial period: over"; else echo "Trial period: good starts `ls $D/bene* 2>/dev/null | wc -l | sed 's/ //g'` of 5"; fi
L=/tmp/clustermap-aacursor.log
if [ -r $L ]; then echo "Last log lines:"; tail -4 $L; else echo "Log: empty (Android Auto not started yet)"; fi
exit 0
