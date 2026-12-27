#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
D=/mnt/persist/aacursor
rm -f $D/spento $D/prova1 $D/prova2 $D/prova3 $D/provato $D/bene*; sync
[ -f $D/spento ] && echo "ERROR: internal memory is not writable" || echo "ON from the next restart."
for C in /fs/sda0 /fs/sda1 /fs/sdb0 /fs/sdb1 /fs/usb0 /fs/usb1; do
    [ -f $C/AACURSOR_OFF ] || [ -f $C/AACURSOR_OFF.txt ] && echo "WARNING: remove AACURSOR_OFF from the card, or it switches off again."
done
exit 0
