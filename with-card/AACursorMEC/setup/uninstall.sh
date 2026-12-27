#!/bin/sh
. "`dirname "$0"`/common.sh"
echo "Removing the cursor. The cluster map stays."
rw $APP || { echo "ERROR: internal memory is not writable."; exit 0; }
if sh "$EDIT" remove; then
    rm -f "$MENU" "$MENU.new" "$JAR" "$JAR.new" "$APP/eso/hmi/lsd/lsd.sh.before_aacursor"
    echo "AACURSOR_REMOVE_OK"
    echo "Restart: press MENU, the knob and the top right key together."
fi
sync
ro $APP
exit 0
