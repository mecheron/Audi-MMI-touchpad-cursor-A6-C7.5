#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
# Installs again from the card in SD1. exec: the installer replaces this folder.
I=/fs/sda0/AACursorMEC/setup/install.sh
grep AACURSOR_INSTALL_OK $I >/dev/null 2>&1 || { echo "Put the cursor card in SD1 and try again."; exit 0; }
exec sh $I
