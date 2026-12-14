# CombatPowerSMP (source project)

A new Paper plugin project for Minecraft Java 1.21.4 / Java 21.

## Features included
- Eight powers: Fire, Lightning, Ice, Shadow, Wind, Earth, Water, Void.
- `/spin` opens three random currently-unowned choices (or fewer if fewer remain).
- One owner per power; selection is checked again when clicked.
- Passive potion effects are reapplied while online and after joining.
- Sneak + left click activates Active 1.
- Sneak + right click activates Active 2.
- `/ultimate` activates the ultimate ability.
- `/tradepower <player>`, `/accepttrade`, `/rejecttrade` exchange ownership.
- Ownership persists in `plugins/CombatPowerSMP/powers.yml`.

## Build in GitHub Codespaces
Run `gradle build` (or `./gradlew build` if you add a Gradle wrapper). The JAR will be in `build/libs/`.

## Important input limitation
A normal Paper server plugin cannot read arbitrary keyboard keys such as G. Therefore this starter uses `/ultimate` for the ultimate trigger. To get Shift+G exactly, add a compatible client-side keybind mod that sends a plugin message/custom payload, then implement its server receiver. This project does not include that client mod.

## Notes
This is a starter implementation, not a tested release. Build it against your target Paper version and test on a backup server first. The abilities are simple starting effects and should be balanced for your SMP.
