# Stube

Your Minecraft main menu becomes a cozy 3D room that fills itself with everything you have achieved.

**Minecraft 1.21.11 · Fabric · client only · needs Fabric API**

![The room in the evening](docs/evening.jpg)

| Day | Night |
|---|---|
| ![Day](docs/day.jpg) | ![Night](docs/night.jpg) |

## What it does

* **Worlds on the shelf:** every singleplayer world stands there as a small model of the place where you last paused. Click it, the camera flies in and the world loads. Worlds you have not opened with Stube yet show their normal icon.
* **19 trophies:** dragon head, elytra, trident, netherite armor, a wolf, an aquarium and more appear once you have earned them. Point at them to see when and where.
* **Old saves count:** advancements and play time are read from all your existing worlds on the first start.
* **Servers on the door:** the first six servers of your list hang there as posters. Click to join.
* **You on the sofa:** your own skin, looking at the mouse. Between 23:00 and 6:00 you are asleep.
* **Real light:** day, evening and night follow your clock. Snow in winter, fireworks on New Year's Eve and New Year's Day.
* **Decorate:** drag furniture with the mouse, rotate with the mouse wheel or R, change wall, floor, fabric and light. Undo with the button or Ctrl+Z.
* **Shaders:** sun shafts, floor reflections, bloom, contact shadows and real firelight. Full, light or off in Decorate. The quality lowers itself if the menu stutters.
* **Time lapse:** the room empties and every trophy returns in the order you earned it.
* **Photo:** saves a clean picture without buttons to the screenshots folder.
* **Share and visit:** copies your room as text. A friend copies it and presses Visit room.

Mouse wheel zooms in the normal menu. **Classic menu** switches back to the vanilla title screen, the Stube button there brings the room back.

Shader packs from Iris only affect worlds, not menus, so the room brings its own shaders. With Iris installed the menu gets a button that opens its shader pack list.

## Privacy

Everything stays in `config/stube`. The room code contains your player name, hours, furniture, and trophies with their dates. It never contains server addresses or world names.

## Build

```
./gradlew build
```

The jar is in `build/libs`. `./gradlew runClientGameTest` plays through the whole flow in the real game and takes screenshots.
