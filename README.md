<p align="center">
<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/brand/banner-still.webp">
  <img src="docs/brand/banner.webp" width="100%" alt="Stube">
</picture>
</p>


<p align="center">A Fabric mod that turns your main menu into a cozy 3D room. It fills itself with everything you have achieved.</p>

<p align="center">
  <a href="CHANGELOG.md"><img src="docs/brand/changelog.webp" height="46" alt="Changelog"></a>
  <a href="https://github.com/KecksKruemmel/stube/issues"><img src="docs/brand/issues.webp" height="46" alt="Issues"></a>
  <a href="https://discord.gg/bPB3p9ranD"><img src="docs/brand/discord.webp" height="46" alt="Discord"></a>
</p>

<p align="center">
  <img alt="Minecraft" src="https://img.shields.io/badge/Minecraft-1.21.11-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Side" src="https://img.shields.io/badge/Side-Client-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Java" src="https://img.shields.io/badge/Java-21-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-All%20rights%20reserved-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white"></a>
</p>

<p align="center"><a href="README.de.md">Deutsche Version</a></p>

<p align="center">
  <img src="docs/evening.jpg" alt="The room in the evening">
</p>

## What it does

**Worlds on the shelf.** Every singleplayer world stands there as a small model of the place where you last paused. Click it, the camera flies in and the world loads. Worlds you have not opened with Stube yet show their normal icon.

**19 trophies.** Dragon head, elytra, trident, netherite armor, a wolf, an aquarium and more appear once you have earned them. Point at them to see when and where. Old saves count too: advancements and play time are read from all your existing worlds on the first start.

![Trophies on the shelf](docs/shelf.jpg)

**Servers on the door.** The first six servers of your list hang there as posters. Click to join.

**You on the sofa.** Your own skin, looking at the mouse. Between 23:00 and 6:00 you are asleep.

**Every menu in the room.** World list, new world, servers, options and the rest open inside the room too. The camera walks to the corner that fits, the world or server you pick lights up, and all buttons match. You can switch this off in Decorate.

![World list](docs/worlds.jpg)

## Your recap

The book on the table tells the story of all your singleplayer worlds: hours, distance, blocks, mobs, deaths and which kind of player you are. The last card can be saved as a picture and shared. Minecraft only keeps totals, so it covers everything you ever played and not just one year.

![Your recap](docs/recap.jpg)

## Pictures, music and servers

**Your screenshots on the walls.** The newest ones hang in four frames. Click one to look closer or to hang up another one.

**Music.** The record player plays the music discs of the game. Click it or the music button.

**Live servers.** The posters show whether a server is online and how many players are on it.

## Day and night

Day, evening and night follow your clock. It snows in winter, and there are fireworks on New Year's Eve and New Year's Day.

<img src="docs/day.jpg" alt="Day" width="49%"> <img src="docs/night.jpg" alt="Night" width="49%">

## Decorate

Drag furniture with the mouse, rotate it with the mouse wheel or **R**, and change wall, floor, fabric and light. Undo with the button or **Ctrl+Z**.

![Decorate](docs/decorate.jpg)

## Shaders

The room has its own: sun shafts, floor reflections, bloom, contact shadows and firelight. Set them to full, light or off in Decorate. The quality lowers itself if the menu stutters.

Shader packs from [Iris](https://modrinth.com/mod/iris) only affect worlds, not menus. With Iris installed the menu gets a button that opens its shader pack list.

## More

| Button | What it does |
|---|---|
| Your recap | The story of all your worlds in a few cards |
| Time lapse | The room empties and every trophy returns in the order you earned it |
| Photo | Saves a clean picture without buttons to the screenshots folder |
| Music | Plays the music discs of the game |
| Share room | Copies your room as text |
| Visit room | Shows the room of a friend whose text you copied |
| Classic menu | Back to the vanilla title screen. The Stube button there brings the room back |

The mouse wheel zooms.

## Installing

You need Minecraft 1.21.11, the [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api). Drop the jar into your `mods` folder next to Fabric API. The mod only runs on the client, servers do not need it. English and German.

## Privacy

Everything stays in `config/stube`. For the posters on the door your game asks the servers in your own list for their status, exactly like the normal server list does. The room code contains your player name, hours, furniture, and trophies with their dates. It never contains server addresses or world names.

## Building

You need JDK 21.

```
./gradlew build
```

The jar ends up in `build/libs/`. `./gradlew runClientGameTest` starts a client that plays through the whole menu and takes screenshots.

## License

All rights reserved, see [LICENSE](LICENSE).
