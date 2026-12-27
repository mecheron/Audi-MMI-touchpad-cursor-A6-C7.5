#!/bin/sh
# build.sh <lsd.jar> <asm.jar> : builds AACursor.jar for both versions.
# lsd.jar: your own unit's lsd.jxe converted to a jar (jxe2jar). It is Audi's
# code: never share it. Needs a JDK that still accepts --release 8.
set -e
cd "$(dirname "$0")"; FW=$1; ASM=$2
for V in no-card with-card; do
    T=$(mktemp -d); cp -r src "$T/src"
    [ $V = with-card ] && cp -r with-card/local "$T/src/"
    mkdir "$T/cls"
    javac -nowarn --release 8 -cp "$FW" -d "$T/cls" $(find "$T/src" -name '*.java')
    # The unit's Java 1.4 VM wants class version 46 and no stack map frames
    find "$T/cls" -name '*.class' | while read -r C; do java -cp "$ASM" StripFrames.java "$C"; done
    jar --create --no-manifest --file "AACursor-$V.jar" -C "$T/cls" .
    rm -rf "$T"
done
ls -l AACursor-*.jar
