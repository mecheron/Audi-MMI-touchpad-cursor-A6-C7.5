# Sourced by the cursor's menu entries.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
CARD=${AAC_CARD:-/fs/sda0}
APP=/mnt/app
JXEFILE=/ifs/lsd.jxe
JARS=$APP/eso/hmi/lsd/jars
JAR=$JARS/AACursor.jar
MENU=$APP/eso/hmi/engdefs/cursore.esd
MENUSRC=$CARD/AACursorMEC/setup/cursore.esd
SRC=$CARD/AACursorMEC/AACursor.jar
EDIT=$CARD/AACursorMEC/lsd_edit.sh
size() { wc -c < "$1" | sed 's/ //g'; }
rw() { mount -uw $1; }
ro() { mount -ur $1 2>/dev/null; }
echo "TOUCHPAD CURSOR for Android Auto v0.9 (with card)"
