# CurseForge upload notes for Villager Union

The main page for the mod. CurseForge's moderation policies (checked 2026-09-27) have no rule against mods whose
code was written with AI; AI-edited showcase images that could misrepresent the mod need a visible disclaimer, and
low-effort or near-duplicate projects are not allowed. Check the rules again before uploading, they may change.

## Project
- **Name:** Villager Union
- **Summary:** Villagers trade fairly at real shops, not in boxes: shop tiers, villagers forging what sells out,
  special orders, blueprints, a village market and labor laws.
- **Categories** (pick what the site offers, for example): Mobs, Economy / Server Utility, Miscellaneous.
- **License:** MIT.
- **Description:** all of `docs/description.md` (pick Markdown as the format in CurseForge's editor). Put the
  trailer's YouTube link in place of TRAILER_LINK, and the friend's nick in place of FRIEND_NICK (or drop that
  sentence).
- **Logo:** `docs/icon.png` (512x512), vvvlg12's villager in a boat under a ban sign.
- **Screenshots:** your own, taken in game (the demo street, a smith at the anvil, the ledger album, a blueprint
  ghost). AI-edited images would need a visible disclaimer.

## Files
Four uploads from `build/libs` (not the `-sources` jars), one per game version and loader. CurseForge asks for
the game version and the loader of each:

| File | Game version | Loader | Required |
|---|---|---|---|
| `villager-union-fabric-0.2.0+26.2.jar` | 26.2 | Fabric | Fabric API |
| `villager-union-fabric-0.2.0+26.3.jar` | 26.3 | Fabric | Fabric API |
| `villager-union-neoforge-0.2.0+26.2.jar` | 26.2 | NeoForge | |
| `villager-union-neoforge-0.2.0+26.3.jar` | 26.3 | NeoForge (a beta for 26.3) | |

For each:
- **Release type:** Beta for the first upload, then Release once players have tried it.
- **Environment:** client and server.
- **Changelog:** the 0.2.0 section of `CHANGELOG.md`.
- **Relations:** Fabric API (required, Fabric files only), Mod Menu (optional, Fabric files only), Jade (optional).
- **Display name:** e.g. `Villager Union 0.2.0 (Fabric 26.3)`, so players pick the right one.
