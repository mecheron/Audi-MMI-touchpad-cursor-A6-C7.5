#!/bin/ksh
# Final script of the touchpad cursor's software update card. The unit runs it
# once. After finalScript.sh of mib2h-cluster-map (MacsInSpace and
# contributors, GPL-3.0), which follows the MQB Coding MIB2 Toolbox.
#
# It runs on the RCC processor, which has very few programs: only ksh
# builtins, touch and "on" here. The rest runs on the multimedia processor.

echo FinalScript for HW ${1} on medium ${2}...

VOLUME="${2}"
if [ -z "$VOLUME" ] || [ ! -d "$VOLUME/AACursorMEC" ]; then
    if [ -d /net/mmx/fs/sda0/AACursorMEC ]; then
        VOLUME=/net/mmx/fs/sda0
    elif [ -d /net/mmx/fs/sdb0/AACursorMEC ]; then
        VOLUME=/net/mmx/fs/sdb0
    else
        echo AACursorMEC folder not found on an SD card.
        touch /tmp/SWDLScript.Result
        exit 0
    fi
fi
# The same card as the multimedia processor sees it
case "$VOLUME" in
    /net/*/*) LOCAL=/${VOLUME#/net/*/} ;;
    *) LOCAL=$VOLUME ;;
esac

on -f mmx /bin/mount -uw $VOLUME
TRACE=$VOLUME/AACursorMEC/final_trace.txt
{
    echo "==== run"
    echo "FinalScript started: HW=${1} medium=${2} card=$VOLUME mmx-path=$LOCAL"
} >> $TRACE 2>&1
on -f mmx /bin/sh $LOCAL/AACursorMEC/final/update_run.sh $LOCAL "${1}" "${2}" >> $TRACE 2>&1
echo "update_run.sh returned $?" >> $TRACE 2>&1
on -f mmx /bin/mount -ur $VOLUME

echo Done.
touch /tmp/SWDLScript.Result
