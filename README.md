<p align="center">
  <img src="src/main/resources/thaumacontinuum-logo.png" alt="Thauma Continuum" width="820">
</p>

# Thauma Continuum

**English** | [简体中文](README.zh-CN.md)

Start by scanning the world to discover aspects, then unlock research, alchemy, infusion, wands, and golem automation to relive the exploration and arcane technology of Thaumcraft 4 in Minecraft 1.20.1.

## Disclaimer

This project is an unofficial remake of Azanor's Minecraft mod *Thaumcraft 4* (Minecraft 1.7.10) for Minecraft 1.20.1 on Forge.

The author is not affiliated with Mojang Studios, Microsoft, Azanor, or Team CoFH.

This project does not distribute any original asset files without authorization, nor does it reuse any unauthorized original source code. It can be used standalone, but includes no in-game assets on its own; to load assets properly, place *Thaumcraft 4* (`4.2.3.5` for Minecraft `1.7.10`) in the `thaumacont/` folder of your game directory (never in `mods/`; not required on a dedicated server), or load any compatible community resource pack.

AI disclosure: this project is developed with generative AI, and its original content includes assets created with generative AI.

## Requirements

- **Platform:** Minecraft `1.20.1`, Forge `47.4.0` or later (`47.x`), Java `17`.
- **Dependencies:** [TerraBlender](https://www.curseforge.com/minecraft/mc-mods/terrablender) `[3.0.1.7,3.1)` and [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) `[5.14.1,6)`. Optional integrations are declared in [`mods.toml`](src/main/resources/META-INF/mods.toml).

## Building

Install JDK 17 (with `JAVA_HOME` configured) and Python 3.8+, then run from the repository root:

```sh
python dependencies/prepare.py
./gradlew assemble
```

On Windows PowerShell, use `py -3 dependencies/prepare.py` and `.\gradlew.bat assemble`. The built mod JAR is output to `build/libs/Thauma-Continuum-<version>.jar`.

## Maintaining and Extending

- Addons, data packs, and resource packs built on this mod are welcome. If an API your addon needs is missing, please open an issue in [GitHub Issues](https://github.com/zer0M1nd/ThaumaContinuum/issues)—we look forward to an ecosystem that needs no internal Mixins.
- Recommended tools: [MCModding](https://github.com/zer0M1nd/MCModding) for agent-assisted maintenance, and [Thaumifier](https://github.com/zer0M1nd/Thaumifier) for writing text in the style of the Thaumonomicon.

## License

This project is released under the **Thauma Continuum License**: source-available for reading, personal builds, pull requests, and independent third-party addon or pack development, with free noncommercial modpack inclusion permitted under its terms, paid modpacks and unauthorized redistribution prohibited, and automatic conversion to the MIT License after one year of author dormancy. See [`LICENSE`](LICENSE) for full terms, and [`CREDITS.md`](CREDITS.md) and [`NOTICE`](NOTICE) for original *Thaumcraft 4* attribution and runtime external-resource notices. External and third-party materials retain their own terms.
