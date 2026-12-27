#!/usr/bin/env python3
"""make_metainfo.py <card dir> <version> <header.bin>: writes metainfo2.txt and
AACursorMEC/final/hashes.txt, which make the card a software update.

After tools/make_metainfo.py of mib2h-cluster-map (MacsInSpace and contributors,
GPL-3.0). The signed header comes unchanged from the MQB Coding MIB2 Toolbox (MIT).
"""
import hashlib, os, sys
sha1 = lambda p: hashlib.sha1(open(p, "rb").read()).hexdigest()
card, version, header = sys.argv[1:4]
final = os.path.join(card, "AACursorMEC", "final")
script, esd = os.path.join(final, "finalScript.sh"), os.path.join(card, "AACursorMEC", "setup", "cursore.esd")
for d, _, names in os.walk(card):
    for n in names:
        b = open(os.path.join(d, n), "rb").read()
        if n.endswith((".sh", ".esd", "block.txt")) and (b"\r" in b or any(c > 127 for c in b)):
            sys.exit(f"{n}: must be LF and ASCII")
names = sorted(n for n in os.listdir(final) if n.endswith(".sh"))
size = lambda n: os.path.getsize(os.path.join(final, n))
hashes = os.path.join(final, "hashes.txt")
open(hashes, "w", newline="\n").write("".join(
    f'FileName = "{n}"\nFileSize = "{size(n)}"\nCheckSum = "{sha1(os.path.join(final, n))}"\n\n' for n in names))
body = f'''[common]
skipSaveTrainName = "true"
vendor = "MQB.Coding"
skipCheckSignatureAndVariant = "true"
region = "Europe"
region2 = "RoW"
region3 = "USA"
region4 = "Japan"
region5 = "China"
region6 = "Taiwan"
region7 = "Korea"
variant = "FM?-*-*-*-*"
release = "Touchpad Cursor {version}"
skipMetaCRC = "true"
skipFileCopyCrc = "true"
skipCheckVariant = "true"
skipCheckRegion = "true"
FinalScript = "./AACursorMEC/final/finalScript.sh"
FinalScriptChecksum = "{sha1(script)}"
FinalScriptMaxTime = "30"
FinalScriptName = "Final Script"

[AACursorMEC\\final\\Dir]
FileSize = "{sum(size(n) for n in names) + os.path.getsize(hashes)}"
CheckSum = "{sha1(hashes).upper()}"

[AACursorMEC]
VendorInfo = "MQB.Coding"
DeviceDescription = "Touchpad Cursor"
DownloadGroup = "AACursorMEC"

[AACursorMEC\\setup\\0\\default\\File]
checkUpdate = "true"
CheckSumSize = "524288"
CheckSum = "{sha1(esd)}"
FileSize = "{os.path.getsize(esd)}"
Version = "{int(''.join(c for c in version if c.isdigit()))}"
Source = "../../cursore.esd"
Destination = "/net/mmx/mnt/app/eso/hmi/engdefs/cursore.esd"
DisplayName = "Touchpad Cursor"
DeleteDestinationDirBeforeCopy = "false"
UpdateOnlyExisting = "false"
'''
open(os.path.join(card, "metainfo2.txt"), "wb").write(open(header, "rb").read() + body.replace("\n", "\r\n").encode("ascii"))
