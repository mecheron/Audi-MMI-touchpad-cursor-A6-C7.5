#!/bin/sh
# Installs the touchpad cursor. Started by the software update (final/update_run.sh).
. "`dirname "$0"`/common.sh"
echo "Installing the cursor. The cluster map is not touched."
refuse() {
    echo "ERROR: $1"
    # The update copies the menu page before this script: without the cursor it would be dead
    if [ ! -f "$JAR" ] && [ -f "$MENU" ]; then rw $APP; rm -f "$MENU"; sync; ro $APP; fi
    exit 0
}
[ -r "$SRC" ] || refuse "AACursor.jar is missing on the card."
[ "$CARD" = /fs/sda0 ] || refuse "this version needs the card in SD1."
[ "`size "$JXEFILE"`" = 44686159 ] || refuse "this is not the tested P3634 firmware. Not installing."
TRAIN=`cat /net/rcc/dev/shmem/version.txt /dev/shmem/version.txt 2>/dev/null | grep MHI2_ER_AU57x_P3634`
[ -n "$TRAIN" ] || refuse "this unit does not report MHI2_ER_AU57x_P3634. Not installing."
grep ClusterMapAaTouch.jar $APP/eso/hmi/lsd/lsd.sh >/dev/null 2>&1 && refuse "the cursor of mib2h-cluster-map is on. Switch it off first: only one can work."
[ -d $APP/eso/hmi/lsd/aacursor ] && refuse "the no-card version is installed. Remove it first."
rw $APP || { echo "ERROR: internal memory is not writable."; exit 0; }
cp "$SRC" "$JAR.new" && [ "`size "$SRC"`" = "`size "$JAR.new"`" ] && mv "$JAR.new" "$JAR"
if [ $? -ne 0 ]; then rm -f "$JAR.new"; ro $APP; echo "ERROR: copy failed."; exit 0; fi
if sh "$EDIT" add; then
    # The menu page is an extra: without it the cursor still works
    if [ -r "$MENUSRC" ] && cp "$MENUSRC" "$MENU.new" 2>/dev/null && [ "`size "$MENUSRC"`" = "`size "$MENU.new"`" ] && mv "$MENU.new" "$MENU"; then
        echo "Cursor page added to the green menu (after the restart)."
    else
        rm -f "$MENU.new" 2>/dev/null; echo "WARNING: Cursor page not added. The cursor works anyway."
    fi
    echo "AACURSOR_INSTALL_OK"
    echo "Leave the card in SD1 and restart: press MENU, the knob and the top right key together."
    echo "If anything goes wrong: take the card out and restart."
else
    rm -f "$JAR"
fi
sync
ro $APP
exit 0
