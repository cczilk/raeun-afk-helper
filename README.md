# Raeun AFK Helper

A RuneLite plugin for the **Prison of Ræun** agility course (The Graveyard).
It darkens the screen with a countdown while the character runs through the low intensity section, 
so you can look away from the game and come back when it is over.

## Features

- **AFK overlay**: the screen darkens with a whole-second countdown, the section name and a
  progress bar for each automatic section. It fades in and out, and lifts a few ticks early so
  you can see the next obstacle.
- **Smart hiding**: a click ingame hides the overlay and it returns after a short idle
  time while the countdown keeps running. Switching tabs or using inventory items does not hide it.
- **Per-section toggles**: choose which sections darken the screen.
- **Notification** when an AFK section finishes (uses RuneLite's notification settings).
- **Highlights** for the obstacles you click by hand, the reward chest (until it is opened) and the
  safe stepping stones.
- **Prevent unsafe jumps**: pushes the Jump option on unsafe stepping stones, and on the final gap
  until the chest has been opened, to the bottom of the menu. Right-click still shows them.
- **Lap tracker**: laps, last and best lap time, Agility XP gained (reset when you leave the course) and per hour (refreshed every 10 s), and sunken treasure per hour.
- **Soft chime** (optional, adjustable volume) when an AFK section finishes.
- **Disable non-AFK stone hopping**: optionally push manual stone jumps to the bottom of the menu.
- Fully configurable: colours, text size and position, fade time, idle time, lift time.

## Settings

All settings are in the plugin's configuration panel, grouped into Overlay & tracker,
Highlights & safety, Notifications and Debug.

## Credits

The AFK tick counts, section start tiles, object ids, the stepping-stone safety check and the
tracking of the jumps between the stones and shipwrecks come from the open-source
[Prison of Raeun AFK](https://github.com/Hampo/prison-of-raeun-afk) plugin by Hampo and D4nders
(BSD-2-Clause, see [LICENSE-prison-of-raeun-afk](LICENSE-prison-of-raeun-afk)). Thank you!

## Building

```
./gradlew build
```

To run RuneLite with the plugin loaded, run `RaeunAfkPluginTest` (in `src/test`) with the program
argument `--developer-mode` and the VM option `-ea`.

## License

BSD 2-Clause. See [LICENSE](LICENSE).
