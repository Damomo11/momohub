# MomoHub

MomoHub is a Fabric mod that brings automation and gameplay utilities into one in-game menu.

## Features

- Inventory and crossbow utilities
- Searchable barrel storage with shulker box support
- Carpet map printing and villager trading
- Vault tracking, free camera, and Happy Ghast controls
- Rule-based automatic replies, configurable shortcuts, and update checks
- Optional server plugins with custom sources and per-server controls
- Microsoft account switching and cancellable automatic reconnect from the multiplayer screen

## Installation

Download the JAR from [Releases](https://github.com/Damomo11/momohub/releases) and install the Fabric API for your Minecraft version. Use Fabric Loader 0.20.0 or newer for 26.4 and 26.4.1, or 0.19.5 or newer for earlier versions.

For a manual install, use the universal JAR ending in `mc1.21.11-26.4.1.jar`. Install only one MomoHub JAR. The file ending in `26.3.jar` lets older installations update in-game.

| Minecraft | Java | Fabric Loader |
| --- | --- | --- |
| 1.21.11 | 21+ | 0.19.5+ |
| 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | 25+ | 0.19.5+ |
| 26.4, 26.4.1 | 25+ | 0.20.0+ |

Open MomoHub with `/momohub` in-game or through Mod Menu. Carpet map printing requires Litematica and MaLiLib on 26.x. Free camera requires MaLiLib on 26.x.

MomoHub follows the Minecraft client language. Its interface is available in English and Simplified Chinese. Automatic updates are off by default on new installations.

Created by Damomo1.

## License

MomoHub's original code is licensed under [MITNC-1.0](LICENSE). Third-party components remain available under their respective licenses, which are included with the project.

The account picker uses [MinecraftAuth 5.0.2](https://repo.maven.apache.org/maven2/net/raphimc/MinecraftAuth/5.0.2/MinecraftAuth-5.0.2-sources.jar) (LGPL-3.0-or-later) and [Lenni0451 Commons](https://github.com/Lenni0451/commons) HTTPClient and Gson 1.9.2 (MIT). These libraries are packaged separately under `META-INF/jars`. MinecraftAuth's license is inside its nested JAR. The Commons license is in `LICENSE-commons.txt`.
