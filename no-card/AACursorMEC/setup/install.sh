#!/bin/sh
# Installs the touchpad cursor in the unit. Started by the software update
# (final/update_run.sh) or by the green menu: TouchCursor > CursorManage > 5.
. "`dirname "$0"`/common.sh"
echo "Installing the cursor. The cluster map is not touched."
refuse() {
    echo "ERROR: $1"
    # The update copies the menu page before this script: without the cursor it would be dead
    if [ ! -d $A/aacursor ] && [ -f $APP/eso/hmi/engdefs/cursore.esd ]; then
        mount -uw $APP 2>/dev/null; rm -f $APP/eso/hmi/engdefs/cursore.esd; sync; mount -ur $APP 2>/dev/null
    fi
    exit 0
}
[ -r $S/AACursor.jar ] || refuse "AACursor.jar is missing on the card."
[ "`size /ifs/lsd.jxe`" = 44686159 ] || refuse "this is not the tested P3634 firmware. Not installing."
TRAIN=`cat /net/rcc/dev/shmem/version.txt /dev/shmem/version.txt 2>/dev/null | grep MHI2_ER_AU57x_P3634`
[ -n "$TRAIN" ] || refuse "this unit does not report MHI2_ER_AU57x_P3634. Not installing."
grep ClusterMapAaTouch.jar $A/lsd.sh >/dev/null 2>&1 && refuse "the cursor of mib2h-cluster-map is on. Switch it off first: only one can work."
[ -f $CARD/AACURSOR_OFF ] || [ -f $CARD/AACURSOR_OFF.txt ] && refuse "remove AACURSOR_OFF from the card first."
mount -uw $APP || { echo "ERROR: internal memory is not writable."; exit 0; }
fail() {
    rm -rf $A/aacursor.new $A/jars/AACursor.jar.new
    [ -d $A/aacursor ] || rm -f $APP/eso/hmi/engdefs/cursore.esd
    sync; mount -ur $APP 2>/dev/null
    echo "ERROR: $1. Installation cancelled."; exit 0
}
# A new number for each install: the start-up script begins the trial period again
K=`cat $A/aacursor/serie 2>/dev/null`; [ -n "$K" ] || K=`cat $D/serie 2>/dev/null`
K=`expr "$K" + 1 2>/dev/null`; [ -n "$K" ] || K=1
rm -rf $A/aacursor.new; mkdir $A/aacursor.new || fail "folder not created"
for F in $S/menu/*.sh $S/lsd_block.txt; do
    N=$A/aacursor.new/`basename $F`
    cp $F $N && same $F $N || fail "copy failed"
done
chmod 755 $A/aacursor.new/*.sh
sh -n $A/aacursor.new/avvio.sh && sh -n $A/aacursor.new/sorveglia.sh || fail "start-up script damaged"
cp $S/AACursor.jar $A/jars/AACursor.jar.new && same $S/AACursor.jar $A/jars/AACursor.jar.new || fail "copy failed"
# From here on the pieces are swapped. A start in between finds sizes that do not match: stock
rm -rf $A/aacursor
mv $A/aacursor.new $A/aacursor && mv $A/jars/AACursor.jar.new $A/jars/AACursor.jar || fail "replacing failed"
if [ ! -f $D/impostazioni.txt ] && [ -f $S/impostazioni.txt ]; then
    mkdir -p $D 2>/dev/null; cp $S/impostazioni.txt $D/impostazioni.txt && echo "Settings copied from the card."
fi
if sh $A/aacursor/lsd_edit.sh add; then
    echo $K > $A/aacursor/serie; size $S/AACursor.jar > $A/aacursor/misura
    # The menu page is an extra: without it the cursor still works
    M=$APP/eso/hmi/engdefs/cursore.esd
    if cp $S/setup/cursore.esd $M.new 2>/dev/null && same $S/setup/cursore.esd $M.new && mv $M.new $M; then
        echo "Cursor page added to the green menu (after the restart)."
    else
        rm -f $M.new 2>/dev/null; echo "WARNING: Cursor page not added. The cursor works anyway."
    fi
    sync
    if [ "`cat $A/aacursor/misura 2>/dev/null`" = "`size $A/jars/AACursor.jar`" ]; then
        echo "AACURSOR_INSTALL_OK"
        echo "Now take the card out and restart: press MENU, the knob and the top right key together."
    else
        echo "ERROR: confirmation not written. The cursor will not start. Try again."
    fi
else
    rm -f $A/jars/AACursor.jar $APP/eso/hmi/engdefs/cursore.esd; rm -rf $A/aacursor
fi
sync
mount -ur $APP 2>/dev/null
exit 0
