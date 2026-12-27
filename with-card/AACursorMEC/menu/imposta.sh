#!/bin/sh
# imposta.sh mostra | normali | <nome> <passo> : the cursor's values, kept on the card.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
CARD=${AAC_TEST_CARD:-/fs/sda0}
F=$CARD/AACursorMEC/impostazioni.txt
[ -n "$AAC_TEST_CARD" ] || mount -uw $CARD
# One value: from the file if it is a number in range, else the normal one
get() {
    V=`sed -n "s/^$1=\([0-9][0-9]*\).*/\1/p" "$F" 2>/dev/null | tail -1`
    [ -n "$V" ] && [ "$V" -ge $3 ] && [ "$V" -le $4 ] || V=$2
}
get velocita 115 40 300; velocita=$V
get attesa 400 200 1000; attesa=$V
get doppiotocco 250 150 700; doppiotocco=$V
get zoom 100 25 400; zoom=$V
get anello 8000 2000 30000; anello=$V
get tasti 1 0 2; tasti=$V
get orizzontale 150 50 300; orizzontale=$V
get inizio 1 0 1; inizio=$V
step() {
    N=`expr $1 + $2`
    [ $N -lt $3 ] && { N=$3; echo "This is the minimum."; }
    [ $N -gt $4 ] && { N=$4; echo "This is the maximum."; }
}
case "$1" in
mostra) ;;
normali) velocita=115; attesa=400; doppiotocco=250; zoom=100; anello=8000; tasti=1; orizzontale=150; inizio=1 ;;
velocita) step $velocita $2 40 300; velocita=$N ;;
attesa) step $attesa $2 200 1000; attesa=$N ;;
doppiotocco) step $doppiotocco $2 150 700; doppiotocco=$N ;;
zoom) step $zoom $2 25 400; zoom=$N ;;
anello) step $anello $2 2000 30000; anello=$N ;;
orizzontale) step $orizzontale $2 50 300; orizzontale=$N ;;
tasti) tasti=`expr $tasti + 1`; [ $tasti -gt 2 ] && tasti=0 ;;
inizio) inizio=`expr 1 - $inizio` ;;
*) echo "ERROR: unknown entry"; exit 0 ;;
esac
if [ "$1" != mostra ]; then
    {
        echo "velocita=$velocita"
        echo "attesa=$attesa"
        echo "doppiotocco=$doppiotocco"
        echo "zoom=$zoom"
        echo "anello=$anello"
        echo "tasti=$tasti"
        echo "inizio=$inizio"
        echo "orizzontale=$orizzontale"
    } 2>/dev/null > "$F"
    sync
    if grep "^orizzontale=$orizzontale" "$F" >/dev/null 2>&1; then echo "SAVED"; else echo "ERROR: cannot write to the card"; exit 0; fi
fi
echo "Ring speed:          $velocita (normal 115)"
echo "Sideways:            $orizzontale % (normal 150)"
echo "Hold before scroll:  $attesa ms (normal 400)"
echo "Double tap time:     $doppiotocco ms (normal 250)"
echo "Zoom strength:       $zoom (normal 100)"
echo "Ring stays visible:  `expr $anello / 1000` s (normal 8)"
[ $inizio = 1 ] && echo "Ring at opening:     yes (normal)" || echo "Ring at opening:     no"
case $tasti in
0) echo "Knob keys:           stock" ;;
1) echo "Knob keys:           top left/right, bottom up/down (normal)" ;;
2) echo "Knob keys:           left side up/down, right side right/left" ;;
esac
[ "$1" = mostra ] || echo "Applies when you next open Android Auto."
exit 0
