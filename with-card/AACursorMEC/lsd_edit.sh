#!/bin/sh
# lsd_edit.sh add|remove|loaded : the cursor's lines in the interface start-up
# script. Written to a new file and checked before it replaces the old one.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
APP=${AAC_TEST_APP:-/mnt/app}
LSD=$APP/eso/hmi/lsd/lsd.sh
NEW=$LSD.aacursor_new
TAG='#AACURSOR'
JXE='BOOTCLASSPATH="$BOOTCLASSPATH:$LSD_DIR/lsd.jxe"'
count() { awk -v t="$TAG" 'index($0, t) { n++ } END { print n + 0 }' "$1"; }
fail() { echo "ERROR: $1. lsd.sh NOT changed."; rm -f "$NEW" 2>/dev/null; exit 1; }

[ -r "$LSD" ] || fail "$LSD is missing"
case "$1" in
loaded) [ "`count "$LSD"`" -eq 3 ]; exit ;;
add|remove) ;;
*) echo "usage: add|remove|loaded"; exit 2 ;;
esac
N=`awk -v j="$JXE" '$0 == j { n++ } END { print n + 0 }' "$LSD"`
[ "$N" -eq 1 ] || fail "lsd.jxe line not recognised"

# The old lines always go first, so add can be repeated.
awk -v t="$TAG" -v j="$JXE" -v op="$1" -v b="`dirname "$0"`/lsd_block.txt" '
    index($0, t) { next }
    op == "add" && $0 == j { while ((getline l < b) > 0) print l }
    { print }' "$LSD" > "$NEW" || fail "writing failed"

WANT=0; [ "$1" = add ] && WANT=3
[ "`count "$NEW"`" -eq $WANT ] || fail "unexpected cursor lines"
awk -v t="$TAG" '
    FNR == 1 { f++ }
    index($0, t) { next }
    f == 1 { a[++n] = $0; next }
    { if (a[++m] != $0) bad = 1 }
    END { exit (bad || m != n || n < 50) ? 1 : 0 }' "$LSD" "$NEW" || fail "other lines changed"
sh -n "$NEW" || fail "the new file has syntax errors"
[ -f "$LSD.before_aacursor" ] || cp -p "$LSD" "$LSD.before_aacursor" || fail "backup copy failed"
chmod 755 "$NEW"
mv "$NEW" "$LSD" || fail "replacing failed"
sync
exit 0
