#!/bin/sh
. "`dirname "$0"`/common.sh"
rw $CARD
O=$CARD/AACursorMEC/log; mkdir -p $O
N=1; while [ -f $O/stato_$N.txt ]; do N=`expr $N + 1`; done
sh "`dirname "$0"`/status.sh" > $O/stato_$N.txt 2>&1
cp /tmp/clustermap-aacursor.log $O/cursore_$N.log 2>/dev/null
for T in 1 2; do cp /tmp/clustermap-aacursor.log.gesti$T $O/gesti_${N}_$T.log 2>/dev/null; done
cp $CARD/AACursorMEC/impostazioni.txt $O/impostazioni_$N.txt 2>/dev/null
for T in dati.log dati-riassunto.txt guida.csv; do cp /tmp/aacursor-$T $O/${N}_$T 2>/dev/null; done
cp $APP/eso/hmi/lsd/lsd.sh $O/lsd_$N.txt 2>/dev/null
sloginfo 2>/dev/null | grep -i -e touch -e InputSource -e AndroidAuto > $O/sistema_$N.log 2>/dev/null
sync
echo "Saved in AACursorMEC/log, run $N. Switch the MMI off before you take the card out."
exit 0
