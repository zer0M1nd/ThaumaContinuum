# Credits & Third-Party Resource Notice

## Original Work & Inspiration

**Thauma Continuum** is an independent, unofficial modern remake based on the gameplay of **Thaumcraft 4** for Minecraft 1.20.1 (Forge). It is not affiliated with, endorsed by, or sponsored by Azanor.

- **Thaumcraft 4 Creator**: **Azanor** ([Azanor13 on CurseForge](https://www.curseforge.com/members/azanor13/projects))
- **Thaumcraft 4 Credits**: CovertJaguar, Dan Scott, Lorc, bonemouse, Scott Killen, Rorax, and chicken_bones.

---

## Repository & Distributed Mod Contents

All source code, modern GLSL 150 core shaders (`assets/thaumacontinuum/shaders/core/`), procedural world-generation and data definitions, and the 30 original or newly redrawn PNG textures distributed in this repository and in official `Thauma-Continuum-*.jar` builds are created for **Thauma Continuum** by **zer0M1nd** (and any future contributors credited here) and are governed by [LICENSE](LICENSE).

### Compile-Time Open-Source Dependencies

The repository references or compiles against the following third-party modding APIs under their respective licenses (none of these mods are bundled inside the `Thauma Continuum` distribution JAR):

- **Minecraft** (Mojang Studios) & **Minecraft Forge** (Forge Development LLC, LGPL-2.1-only / Apache-2.0 build tooling)
- **Just Enough Items (JEI) API** by mezz — MIT License (see `libs/JEI-LICENSE.txt`)
- **TerraBlender** by Adubbz — LGPL-3.0-only (external runtime dependency)
- **Curios API** by C4 / Illusive Soulworks — LGPL-3.0-or-later (external runtime dependency)
- Optional compile-only integration targets: **Applied Energistics 2**, **Functional Storage**, **KubeJS / Rhino / Architectury**.

---

## Runtime-Downloaded & External Resources (Not Covered by `LICENSE`)

**Thauma Continuum** does **not** redistribute proprietary assets, textures, 3D models, sounds, legacy shaders, or research prose from original *Thaumcraft 4* or any third-party legacy mod. Build-time isolation checks verify that no original asset hashes or original language entries enter any distributed archive.

Instead, at runtime (on first client launch, or when verified archives are already present in the local `<instance>/thaumacont/` folder), the mod reads or downloads unmodified external archives directly on the user's machine:

| Runtime Resource Category | Upstream Source / Mechanism | Purpose at Runtime | Rights & License Status |
| --- | --- | --- | --- |
| **Original Thaumcraft 4 Archive** (`Thaumcraft-1.7.10-4.2.3.5.jar`) | Official CurseForge distribution (`files/2227552`) / authorized download mirrors, or user-supplied local JAR verified by SHA-256 | Supplies original 1.7.10 textures, models, sound effects, legacy post-processing shaders (`desaturatetc`, `hunger`, `color_convolve2`), and base localization strings locally at runtime | Copyright Azanor and respective original asset/sound rightsholders. **Not covered by `Thauma Continuum License` or its Section 4 MIT dormancy clause.** |
| **Optional Community Localization Overlays** | Fetched on demand at runtime from upstream public community repositories when applicable and cached locally | Supplies legacy community translation strings (e.g., Simplified/Traditional Chinese localization overlays) to which local span-verified errata are applied in memory | Retained by their respective community translators and upstream repositories under their own terms. **Not covered by `Thauma Continuum License`.** |
| **Addon-Declared Legacy Archives** | Declared independently by installed third-party or series addons in each addon's own `data/<modid>/thaumacontinuum/original_resources.json` | *Thauma Continuum* provides only the generic download and SHA-256/bytecode verification engine; each addon specifies what archive to fetch and where to fetch it | Retained by the respective original mod authors under their own licenses. **Not covered by `Thauma Continuum License`.** |

> **Important Scope Notice**: As stated in Section 5 of [LICENSE](LICENSE), neither the `Thauma Continuum License` nor any automatic conversion to the MIT License under Section 4 grants any permission or license over original *Thaumcraft 4* files, addon-declared legacy archives, or any other external resources downloaded or read at runtime.
