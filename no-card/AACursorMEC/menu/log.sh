#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
A=/mnt/app/eso/hmi/lsd; D=/mnt/persist/aacursor
CARD=
for C in /fs/sda0 /fs/sdb0; do [ -d $C ] && { CARD=$C; break; }; done
[ -n "$CARD" ] || { echo "Insert an SD card (SD1 or SD2) and try again."; exit 0; }
mount -uw $CARD 2>/dev/null
O=$CARD/AACursorMEC/log; mkdir -p $O
N=1; while [ -f $O/stato_$N.txt ]; do N=`expr $N + 1`; done
sh "`dirname "$0"`/stato.sh" 2>/dev/null > $O/stato_$N.txt
[ -s $O/stato_$N.txt ] || { echo "ERROR: cannot write to the card"; exit 0; }
ls -l $D >> $O/stato_$N.txt 2>&1
cp /tmp/clustermap-aacursor.log $O/cursore_$N.log 2>/dev/null
for T in 1 2; do cp /tmp/clustermap-aacursor.log.gesti$T $O/gesti_${N}_$T.log 2>/dev/null; done
cp $D/impostazioni.txt $O/impostazioni_$N.txt 2>/dev/null
for T in dati.log dati-riassunto.txt guida.csv; do cp /tmp/aacursor-$T $O/${N}_$T 2>/dev/null; done
cp $A/lsd.sh $O/lsd_$N.txt 2>/dev/null
sloginfo 2>/dev/null | grep -i -e touch -e InputSource -e AndroidAuto -e DSIAdapter.startService > $O/sistema_$N.log
sync
echo "Saved in AACursorMEC/log, run $N. Switch the MMI off before you take the card out."
exit 0
