# Server Rack Bridge

NeoForge 26.2 addon for [MrCrayfish's Furniture Mod: Refurbished](https://www.curseforge.com/minecraft/mc-mods/refurbished-furniture).

The first playable slice adds a powered server rack and a **Server Console** app to Refurbished's built-in computers. Link a computer and a rack into the same Refurbished electricity network, then use the app to read and write key/value data. Each rack stores up to 32 entries; keys are limited to 64 characters and values to 256.

## Requirements

- Minecraft 26.2
- NeoForge 26.2
- Refurbished Furniture 1.0.25

## Build

Use Java 25 and run `./gradlew build`. The build resolves the Refurbished Furniture API from its public GitHub release.

The rack participates in Refurbished's electricity graph as a powered module node. Place it in the same wired network as a powered computer; the Server Console app only exposes powered racks that are linked to that computer.
