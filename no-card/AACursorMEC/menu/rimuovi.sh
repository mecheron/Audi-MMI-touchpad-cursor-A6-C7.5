#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
# Removes everything from the unit. Works on a copy of itself, as its folder goes too.
if [ "$1" != copia ]; then
    cp "$0" /tmp/aacursor-rimuovi.sh && cp "`dirname "$0"`/lsd_edit.sh" /tmp/aacursor-lsd_edit.sh || { echo "ERROR: copy failed. Nothing was removed."; exit 0; }
    sh /tmp/aacursor-rimuovi.sh copia
    rm -f /tmp/aacursor-rimuovi.sh /tmp/aacursor-lsd_edit.sh
    exit 0
fi
APP=/mnt/app; A=$APP/eso/hmi/lsd
echo "Removing the cursor. The cluster map stays."
mount -uw $APP || { echo "ERROR: internal memory is not writable."; exit 0; }
if sh /tmp/aacursor-lsd_edit.sh remove; then
    rm -f $APP/eso/hmi/engdefs/cursore.esd $APP/eso/hmi/engdefs/cursore.esd.new $A/jars/AACursor.jar $A/jars/AACursor.jar.new $A/lsd.sh.before_aacursor
    rm -rf $A/aacursor $A/aacursor.new /mnt/persist/aacursor
    echo "AACURSOR_REMOVE_OK"
    echo "Restart: press MENU, the knob and the top right key together."
fi
sync
mount -ur $APP 2>/dev/null
exit 0
