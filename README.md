# Audi MMI touchpad cursor for Android Auto (A6 C7.5)

A free cursor for Android Auto, moved with the MMI touchpad: a ring you can put anywhere on the screen, with tap to click, scroll and zoom. Without it, the touchpad can only jump from button to button.

![The ring moving over the Android Auto screen](media/cursor-demo.gif)

[Longer video](media/cursor-demo.mp4), filmed in the parked car.

> **Tested in one car:** Audi A6 Avant C7.5, `MHI2_ER_AU57x_P3634`, wireless Android Auto through an adapter. The installer refuses any other firmware. It changes your car's start-up files: use it at your own risk. Install and try it only while parked.

## Who made this

I'm a mechanical engineer specialised in vehicles, not a professional programmer. It has been checked on a simulated unit and in my own car, and nobody else has reviewed the code yet. Reviews and corrections are welcome.

## You need

- Firmware `MHI2_ER_AU57x_P3634`, with the square touchpad and four keys around the knob.
- [mib2h-cluster-map](https://github.com/mib2h/mib2h-cluster-map) already installed: it also switches on the green menu, where the cursor's settings are. The cluster map itself is not changed. A separate installation would be possible, but anyone who goes as far as modifying their MMI will probably want the map on the cluster too.
- An **empty** SD card, FAT32. Do not use your cluster map card.

**The cluster map has its own touchpad cursor** in its next versions, for more cars. Use one or the other: this installer stops if the other one is on. This one adds zoom, and the four keys as single directions.

## Two versions

| | No card | With card |
| --- | --- | --- |
| Card | Only for installing | Stays in SD1 |
| Start-up | No wait | Waits up to 5 s for the card, the full 5 s without one |
| To go back to stock | Green menu, or the emergency card | Take the card out and restart |
| Settings | In the unit | On the card |
| Tested in a car | v0.9, installed as an update: ring at opening, click and scroll work | v0.6, installed another way. Not yet as an update |

Both are experimental. The card version is the easiest to undo.

## Install

Park, keep the engine running or a charger connected, and never switch the ignition off while it installs.

1. Copy the contents of the zip to the root of the empty card. Put it in SD1, with SD2 empty.
2. Hold **MENU** until the service screen appears, then choose the software update entry > `Update` > the SD card > **Touchpad Cursor** > `Standard`.
3. In the list only **AACursorMEC** must be on `Y`. Start with `Update` and let it run: the MMI restarts.
4. At the end AACursorMEC is `OK`: choose `Continue`. A screen then asks for a diagnostic tester to document the update: choose to cancel it. The MMI restarts, and an entry stays in the fault memory of module 5F.
5. No-card version: take the card out. Card version: leave it in.
6. Restart the MMI: press **MENU, the knob and the top right key** together. If nothing happens, hold them until the screen goes black.

The report is `AACursorMEC/update_result.txt` on the card. A good one has `AACURSOR_INSTALL_OK`.

**Updating the no-card version:** new files on the card, card in SD1, then green menu > `TouchCursor` > `CursorManage` > **5. Install or update from the card**, and restart.

## Use

![Touchpad, knob and four keys](media/controls.jpg)

| Do this | To |
| --- | --- |
| Open Android Auto | See the ring for 8 s, in the middle. Until you use it, the knob works as stock |
| Move a finger on the touchpad | Move the ring |
| Tap, or press the knob | Click |
| Hold still for 0.4 s, then move | Drag or scroll |
| Tap, then touch again and move up or down | Zoom |
| Four keys around the knob: top left, top right, bottom left, bottom right | Left, right, up, down: the ring if it is visible, otherwise the map |
| Both top keys, both bottom keys | Zoom in, zoom out |
| Both right keys | Show or hide the ring |

Speed, timing, zoom strength and key layout: green menu > `TouchCursor`. Changes apply when you next open Android Auto.

## If something goes wrong

**Card version:** take the card out and restart.

**No-card version:**

- Make an emergency card before you install: an empty file named `AACURSOR_OFF.txt` on another SD card. Put it in, switch on, wait a minute, restart. The cursor then stays off until you switch it on again under `TouchCursor` > `CursorManage`.
- During the first 5 good starts, three starts in a row that are not confirmed switch the cursor off by itself. Leave the MMI on for at least 2 minutes at each of these starts, or a good one may not be counted.

These cover a cursor that stops the interface from starting. They cannot cover every possible fault of the unit.

**Remove:** green menu > `TouchCursor` > `CursorManage` > 4 (no-card version), or put a file named `UNINSTALL.txt` in the `AACursorMEC` folder of the card and run the update again (both). Only the cursor's own lines leave `lsd.sh`: anything else added there stays.

## Reporting

Use **Save logs** and attach the files from `AACursorMEC/log`. They can hold details of what you did on the screen's touchpad and of the unit, so look through them first.

## Support this project

The cursor is free and always will be. If you find it useful, you can [buy me a coffee via PayPal](https://paypal.me/mecheron). Donations are optional and do not include support or any guarantee. The cursor builds on the work of [TfourJ](https://github.com/TfourJ/MIB2-Patcher) and [LuKa](https://github.com/luka-dev/mib2q-carplay-rgi): please have a look at their projects too.

## Licence and thanks

GPL-3.0-or-later. The cursor builds on the work of TfourJ (MIB2-Patcher) and LuKa (mib2q-carplay-rgi); the software update card follows the one of mib2h-cluster-map, by MacsInSpace and contributors. See [NOTICE.md](NOTICE.md).
