#!/bin/sh
. "`dirname "$0"`/common.sh"
if sh "$EDIT" loaded; then echo "Start-up lines: present"; else echo "Start-up lines: absent"; fi
if [ -f "$JAR" ]; then echo "Program: installed, `size "$JAR"` bytes"; else echo "Program: absent"; fi
if [ -f "$CARD/AACursorMEC/ATTIVO.txt" ]; then echo "Card: turns the cursor on"; else echo "Card: does NOT turn the cursor on"; fi
L=/tmp/clustermap-aacursor.log
if [ -r $L ]; then echo "Last log lines:"; tail -12 $L; else echo "Log: empty (Android Auto not started yet)"; fi
exit 0
