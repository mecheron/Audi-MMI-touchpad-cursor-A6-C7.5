#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
D=/mnt/persist/aacursor
echo "from the menu" 2>/dev/null > $D/spento; sync
[ -s $D/spento ] && echo "OFF from the next restart. Settings are kept." || echo "ERROR: internal memory is not writable"
exit 0
