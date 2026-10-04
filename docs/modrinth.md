# Modrinth upload notes for Villager Union

The description itself is docs/description.md: paste all of it into the "Description" field (the same text goes to
CurseForge). Put the trailer's YouTube link in place of TRAILER_LINK, or delete that line.

Project settings to fill in on Modrinth:
- Name: Villager Union
- URL: villager-union
- Summary: Villagers trade fairly at real shops, not in boxes: shop tiers, villagers forging what sells out, special orders, blueprints, a village market and labor laws.
- Categories: Economy, Game Mechanics, Utility (and "Mobs" if you want a fourth)
- Environment: Client and server (required on the server; on the client for the screens, blocks and items)
- License: MIT
- Version upload, four files from build/libs, one Modrinth version each (Modrinth ties a file to its loaders and
  game versions):
  - villager-union-fabric-0.2.0+26.2.jar: game version 26.2, loader Fabric
  - villager-union-fabric-0.2.0+26.3.jar: game version 26.3, loader Fabric
  - villager-union-neoforge-0.2.0+26.2.jar: game version 26.2, loader NeoForge
  - villager-union-neoforge-0.2.0+26.3.jar: game version 26.3, loader NeoForge (NeoForge for 26.3 is a beta)
  Dependencies: Fabric API (required, Fabric files only), Mod Menu (optional, Fabric), Jade (optional)
- Gallery: your own screenshots from the game (the demo street, a smith at the anvil, the ledger album, a blueprint ghost)

Modrinth rules on generative AI (modrinth.com/legal/rules, section 6, August 2026) apply to this project:
- The code and the placeholder textures were made with an AI assistant (Claude); the ledger
  texture is the assistant's draft, finished by vvvlg12 in Aseprite (vvvlg12 redrew the emerald). The
  "Contains AI-generated content" disclosure must be set.
- Icons and gallery images may not be created by or derived from generative AI. The icon (docs/icon.png, 512x512,
  the same picture as the mod's icon.png) is vvvlg12's: a villager in a boat under a ban sign, made from an in-game
  render; the assistant only took away the white background, padded it to a square and scaled it.
- Projects whose contents are primarily or entirely AI output may not be published publicly. Read the rules
  and decide before uploading; don't hide how the mod was made.
- Screenshots: take your own in game (ideally after redrawing the textures); the ones in docs/screenshots are
  from automated tests and show the assistant's placeholder textures.
- Adjust "How it was made" in docs/description.md to what is true when you upload: put the friend's nick in
  place of FRIEND_NICK (or drop that sentence if the models go), and say so if you redraw textures.
