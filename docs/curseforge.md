# CurseForge upload notes for Village Guilds

The main page for the mod. CurseForge's moderation policies (checked 2026-09-27) have no rule against mods whose
code was written with AI; AI-edited showcase images that could misrepresent the mod need a visible disclaimer, and
low-effort or near-duplicate projects are not allowed. Check the rules again before uploading, they may change.

## Project
- **Name:** Village Guilds
- **Summary:** Villagers trade fairly in real shops, not in boxes: shop tiers, villagers forging what sells out,
  special orders from masters, blueprints, a market board and village laws.
- **Categories** (pick what the site offers, for example): Mobs, Economy / Server Utility, Miscellaneous.
- **License:** MIT.
- **Description:** everything in `docs/modrinth.md` from the `# Village Guilds` heading on, including the
  "How it was made" section. CurseForge's editor accepts Markdown when you pick it as the format.
- **Logo:** `docs/icon.png` (512x512), vvvlg's boat under a ban sign.
- **Screenshots:** your own, taken in game (the demo street, a smith at the anvil, the ledger album, a blueprint
  ghost). AI-edited images would need a visible disclaimer.

## Files
Four uploads from `build/libs` (not the `-sources` jars), one per game version and loader. CurseForge asks for
the game version and the loader of each:

| File | Game version | Loader | Required |
|---|---|---|---|
| `village-guilds-fabric-0.2.0+26.2.jar` | 26.2 | Fabric | Fabric API |
| `village-guilds-fabric-0.2.0+26.3.jar` | 26.3 | Fabric | Fabric API |
| `village-guilds-neoforge-0.2.0+26.2.jar` | 26.2 | NeoForge | |
| `village-guilds-neoforge-0.2.0+26.3.jar` | 26.3 | NeoForge (a beta for 26.3) | |

For each:
- **Release type:** Beta for the first upload, then Release once players have tried it.
- **Environment:** client and server.
- **Changelog:** the 0.2.0 section of `CHANGELOG.md`.
- **Relations:** Fabric API (required, Fabric files only), Mod Menu (optional, Fabric files only), Jade (optional).
- **Display name:** e.g. `Village Guilds 0.2.0 (Fabric 26.3)`, so players pick the right one.
