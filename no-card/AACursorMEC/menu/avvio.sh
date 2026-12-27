#!/bin/sh
# Run by lsd.sh before the interface starts. Exit code 7 loads the cursor.
# Anything else, also a damaged script, starts the interface as stock.
#
# Boot guard: until 5 starts have gone well, each start leaves a mark in memory
# that is only removed once the interface is up. After 3 starts in a row with
# no such confirmation the cursor switches itself off (file "spento").
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
D=/mnt/persist/aacursor
H=/eso/hmi/lsd/aacursor
JAR=/eso/hmi/lsd/jars/AACursor.jar
T=/tmp/aacursor-avvio.txt
no() { echo "$1" 2>/dev/null > $T; exit 1; }

W=`cat $H/misura 2>/dev/null`; K=`cat $H/serie 2>/dev/null`
[ -n "$K" ] && [ -n "$W" ] && [ "`wc -c < $JAR 2>/dev/null | sed 's/ //g'`" = "$W" ] || no "Not loaded: program missing or damaged"
[ -d $D ] || mkdir $D 2>/dev/null
if [ "`cat $D/serie 2>/dev/null`" != "$K" ]; then
    # First start after an install: the trial period begins again
    rm -f $D/spento $D/provato $D/prova1 $D/prova2 $D/prova3 $D/bene* $D/misura 2>/dev/null
    echo $K 2>/dev/null > $D/serie; sync
    [ "`cat $D/serie 2>/dev/null`" = "$K" ] || no "Not loaded: memory not writable"
fi
[ -f $D/spento ] && no "Not loaded: switched off"
if [ ! -f $D/provato ]; then
    if [ -f $D/prova3 ]; then
        echo "three starts not confirmed" 2>/dev/null > $D/spento; sync
        no "Not loaded: three starts in a row not confirmed"
    fi
    N=1; [ -f $D/prova1 ] && N=2; [ -f $D/prova2 ] && N=3
    echo x 2>/dev/null > $D/prova$N
    # No mark, no protection: then start as stock
    [ -s $D/prova$N ] || no "Not loaded: memory not writable"
    sync
fi
echo "Loaded" 2>/dev/null > $T

# On its own, so the start-up never waits for it
sh /eso/hmi/lsd/aacursor/sorveglia.sh </dev/null >/dev/null 2>&1 &
exit 7
