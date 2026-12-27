# Sourced by the cursor's menu entries.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
# The update passes the card it runs from
CARD=${AAC_CARD:-/fs/sda0}
APP=/mnt/app
A=$APP/eso/hmi/lsd
D=/mnt/persist/aacursor
S=$CARD/AACursorMEC
size() { wc -c < "$1" 2>/dev/null | sed 's/ //g'; }
same() { [ -s "$1" ] && [ "`size "$1"`" = "`size "$2"`" ]; }
echo "TOUCHPAD CURSOR for Android Auto v0.9 (no card)"
