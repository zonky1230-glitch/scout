# Scout: player and base detection for Fabric 1.21.11

## Build
Option A (on a PC): install JDK 25, open this folder in a terminal, run
`gradlew.bat build` (Windows) or `./gradlew build` (Mac/Linux).
The mod is `build/libs/scout-1.1.0.jar`.

Option B (in a browser): upload the whole folder, including `.github`, to a new
GitHub repository. Open the Actions tab, wait for "build", download `scout-mod`.

## Install
Install Fabric Loader for 1.21.11, then put Fabric API and the Scout jar in `mods`.

## Use
Right Shift opens and closes the menu. Set your RTP command there, then turn Auto RTP on.
It sends the command, waits for the teleport, waits for chunks, scans, and reports.
It stops if you take damage, if no teleport happens in 30s, or (optional) on a sus result.
The minimum delay between RTPs is 5s; set it to at least the server's cooldown.

Freecam: G by default (change it in the menu or in Controls). Move with your usual keys,
sprint to double speed, scroll to change speed. It turns off if you are hurt or teleported.

## Ratings
- CONFIRMED: a player entity below Y=0.
- LIKELY: score at or above `susScore` (default 6).
- POSSIBLE: something weaker.
No result does not prove a chunk is empty.

False alarms: villages, mineshafts and other structures contain chests, torches and
furnaces. Anti-xray and mobs can cause block updates.

Signal logger writes `scout-signals.csv` in your game folder
(time, signal, x, y, z, distance).
Settings are saved in `config/scout.json` (`yLimit` and `susScore` can be edited there).
