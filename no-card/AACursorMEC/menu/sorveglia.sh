#!/bin/sh
# Started by avvio.sh, runs next to the interface for at most 5 minutes: confirms
# that this start went well, and looks for the emergency file on a card.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
D=/mnt/persist/aacursor
T=/tmp/aacursor-avvio.txt
up() { sloginfo 2>/dev/null | grep -c 'DSIAdapter.startService'; }
B=0; [ -f /tmp/aacursor-avviato ] && B=`up`
echo x > /tmp/aacursor-avviato
I=0; OK=no
while [ $I -lt 300 ]; do
    for C in /fs/sda0 /fs/sda1 /fs/sdb0 /fs/sdb1 /fs/usb0 /fs/usb1; do
        [ -f $C/AACURSOR_OFF ] || [ -f $C/AACURSOR_OFF.txt ] || continue
        echo "AACURSOR_OFF file on the card" > $D/spento; sync
        echo "Switched off by the card, from the next start" >> $T
        exit 0
    done
    if [ $OK = no ] && [ $I -ge 30 ] && [ `expr $I % 10` = 0 ]; then
        N=`up`; [ -n "$N" ] && [ "$N" -gt "$B" ] && { OK=$I; }
    fi
    # Still alive 20 s after the interface came up: this start went well
    if [ $OK != no ] && [ $I -ge `expr $OK + 20` ]; then
        if [ ! -f $D/provato ]; then
            rm -f $D/prova1 $D/prova2 $D/prova3
            N=1; while [ -f $D/bene$N ]; do N=`expr $N + 1`; done
            echo x > $D/bene$N
            [ $N -ge 5 ] && { echo x > $D/provato; rm -f $D/bene*; }
            sync
        fi
        echo "Start confirmed" >> $T
        exit 0
    fi
    # A missing sleep must not turn this into a busy loop
    sleep 1 || exit 0
    I=`expr $I + 1`
done
echo "Start NOT confirmed" >> $T
