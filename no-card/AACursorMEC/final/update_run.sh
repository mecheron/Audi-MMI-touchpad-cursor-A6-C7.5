#!/bin/sh
# update_run.sh <card path> <HW> <medium> : run by finalScript.sh on the
# multimedia processor. Installs the cursor, or removes it when a file whose
# name starts with UNINSTALL is in the AACursorMEC folder of the card.
# The report is AACursorMEC/update_result.txt on the card.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
AAC_CARD=$1
export AAC_CARD
P=$AAC_CARD/AACursorMEC
R=$P/update_result.txt
if [ -f "$R" ]; then
    N=1; while [ -e "$P/update_result.$N.txt" ]; do N=`expr $N + 1`; done
    mv "$R" "$P/update_result.$N.txt"
fi
MODE=install
for F in "$P"/*; do
    case "${F##*/}" in
        [Uu][Nn][Ii][Nn][Ss][Tt][Aa][Ll][Ll]*) MODE=uninstall ;;
    esac
done
{
    echo "Mode: $MODE (HW=$2 medium=$3 card=$AAC_CARD)"
    grep "Current train" /net/rcc/dev/shmem/version.txt 2>/dev/null
    ls -ld /mnt/persist /mnt/persist/aacursor 2>&1
    sh "$P/setup/$MODE.sh"
} > "$R" 2>&1
sync
exit 0
