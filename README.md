<h1 align="center">Better Questing Modern</h1>
<p align="center"><a href="https://github.com/Yang120231/BetterQuestingModern/releases/latest">Download</a></p>
<p align="center">Explore, track and edit quests on a full-screen map while keeping your existing layout and progress.</p>
<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.7.10-548342?style=for-the-badge" alt="Minecraft 1.7.10">
  <a href="https://github.com/GTNewHorizons/BetterQuesting"><img src="https://img.shields.io/badge/Better_Questing-3.8.94--GTNH-386c91?style=for-the-badge" alt="Better Questing 3.8.94-GTNH"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-d97706?style=for-the-badge" alt="MIT"></a>
</p>
<p align="center"><b>English</b> · <a href="README_ZH_CN.md">简体中文</a></p>

Better Questing Modern (BQM) is a Forge add-on for [Better Questing](https://github.com/GTNewHorizons/BetterQuesting). Open an existing world to see the same chapters, quest positions and prerequisites. Better Questing continues to handle team progress, task detection and rewards. No database conversion is required.

## Installation

| Component | Target version | Purpose |
| --- | --- | --- |
| Minecraft with Forge | 1.7.10 · 10.13.4.1614 | Game and loader |
| Better Questing | 3.8.94-GTNH | Required quest system |
| GTNHLib | 0.11.58 | Required library |
| Not Enough Items | 2.8.176-GTNH | Optional recipe and usage lookup |
| BetterQuestingResearch | 0.1.0 | Optional research system |

Place `BetterQuestingModern-1.0.0.jar` in the client's `mods` folder. For multiplayer editing, install the same BQM version on the server.

## Using the quest book

- **Open the map** with the grave accent key or the usual Better Questing book. Disable `replaceBook` to keep the original book shortcut.
- **Find a quest** with Ctrl+F. Search by title, description, chapter, item or objective. Use the arrows on a quest card to jump to prerequisites and dependent quests.
- **Plan a route** by panning and zooming around the cursor. The map remembers your chapter, position and zoom for each world. Pin objectives to the HUD to track them while playing.
- **Check recipes** by hovering over an item and pressing R for recipes or U for uses with NEI installed.
- **Claim rewards** by chapter or across all chapters. For choice rewards, select one item per group and wait for server confirmation before claiming.

The sidebar opens directly into the chapter list. The handbook, technology overview and research center shortcuts appear only when BetterQuestingResearch is loaded. Install that mod on both sides for research points, workstations and unlocks.

## Editing a quest line

Enable Better Questing edit mode with operator permissions. Select multiple nodes to align, distribute or snap them to a grid. Connect prerequisites, check for cycles and choose straight, elbow or curved links. Add text, images and frames to guide players through a chapter.

Back up your world before editing. The editor writes quest and chapter definitions back to Better Questing. BQM keeps additional files under `betterquesting/modern/` in the world folder.

| File | Contents |
| --- | --- |
| `visuals.dat` | Quest map display settings |
| `previous.dat` | Previous quest book revision |
| `backup.dat` | Manual editor backup |

## Building from source

The Gradle daemon uses JDK 25. The Minecraft client targets Java 8. You can build BQM without BetterQuestingResearch.

```powershell
.\gradlew.bat build
```

The distributable file is `build/libs/BetterQuestingModern-1.0.0.jar`.

## License

Original code and assets are available under the [MIT License](LICENSE). Modpack inclusion, modification and redistribution are welcome. Keep the copyright and permission notice with copies. Third-party content and dependencies remain under their respective licenses.
