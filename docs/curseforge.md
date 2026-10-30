# CurseForge upload notes for Villager Union

The main page for the mod. CurseForge's moderation policies (checked 2026-09-27) have no rule against mods whose
code was written with AI; AI-edited showcase images that could misrepresent the mod need a visible disclaimer, and
low-effort or near-duplicate projects are not allowed. Check the rules again before uploading, they may change.

## Project
- **Name:** Villager Union
- **Summary:** Villagers trade fairly at real shops, not in boxes, and their union rallies when you don't: shop
  tiers, villagers forging what sells out, special orders, blueprints, a village market and labor laws.
- **Categories** (pick what the site offers, for example): Mobs, Economy / Server Utility, Miscellaneous.
- **License:** MIT.
- **Description:** all of `docs/description.md` (pick Markdown as the format in CurseForge's editor).  The trailer link and the
  credits are in it.
- **Logo:** `docs/icon.png` (512x512), vvvlg12's villager in a boat under a ban sign.
- **Screenshots:** your own, taken in game: the list in docs/modrinth.md ("Screenshots to take for 0.3.0"). AI-edited
  images would need a visible disclaimer.
- **How it was made:** keep the section of docs/description.md: the code was written with an AI assistant (Claude),
  the icon and the ledger texture are vvvlg12's, and the board, sign and placard models are martyr_1's and the rich village houses `_gerostray_`'s, with thanks.

## Files
Six uploads from the folder `Готовый мод/<version>` at the root (every build puts the jars there, without the
`-sources` ones), one per game version and loader. CurseForge asks for
the game version and the loader of each:

| File | Game version | Loader | Required |
|---|---|---|---|
| `villager-union-fabric-0.4.0-mc26.2.jar` | 26.2 | Fabric | Fabric API |
| `villager-union-fabric-0.4.0-mc26.3.jar` | 26.3 | Fabric | Fabric API |
| `villager-union-fabric-0.4.0-mc1.21.1.jar` | 1.21.1 | Fabric | Fabric API |
| `villager-union-neoforge-0.4.0-mc26.2.jar` | 26.2 | NeoForge | |
| `villager-union-neoforge-0.4.0-mc26.3.jar` | 26.3 | NeoForge (a beta for 26.3) | |
| `villager-union-neoforge-0.4.0-mc1.21.1.jar` | 1.21.1 | NeoForge | |

For each:
- **Release type:** Release (from 0.3.1). Beta files stay hidden for many players: launchers and the site filter them out by default.
- **Environment:** client and server.
- **Changelog:** the 0.4.0 section of `CHANGELOG.md` (for 1.21.1 players, who never had the mod, the whole mod is new:
  point them to the description).
- **Relations:** Fabric API (required, Fabric files only), Mod Menu (optional, Fabric files only), Jade (optional).
- **Display name:** e.g. `Villager Union 0.4.0 (Fabric 1.21.1)`, so players pick the right one.
