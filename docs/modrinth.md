# Modrinth upload notes for Villager Union

The description itself is docs/description.md: paste all of it into the "Description" field (the same text goes to
CurseForge). The trailer link and the credits are filled in.

Project settings to fill in on Modrinth:
- Name: Villager Union
- URL: villager-union
- Summary: Villagers trade fairly at real shops, not in boxes, and their union rallies when you don't: shop tiers, villagers forging what sells out, special orders, blueprints, a village market and labor laws.
- Categories: Economy, Game Mechanics, Utility (and "Mobs" if you want a fourth)
- Environment: Client and server (required on the server; on the client for the screens, blocks and items)
- License: MIT
- Version upload, four files from `Готовый мод/<version>`, one Modrinth version each (Modrinth ties a file to its loaders and
  game versions):
  - villager-union-fabric-0.3.0+26.2.jar: game version 26.2, loader Fabric
  - villager-union-fabric-0.3.0+26.3.jar: game version 26.3, loader Fabric
  - villager-union-neoforge-0.3.0+26.2.jar: game version 26.2, loader NeoForge
  - villager-union-neoforge-0.3.0+26.3.jar: game version 26.3, loader NeoForge (NeoForge for 26.3 is a beta)
  Dependencies: Fabric API (required, Fabric files only), Mod Menu (optional, Fabric), Jade (optional)
- Version 0.3.0: version number `0.3.0`, release channel Beta (the union is new), changelog: the 0.3.0 section of
  CHANGELOG.md
- Gallery: your own screenshots from the game, the list below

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
- Adjust "How it was made" in docs/description.md if that changes (the board, sign and placard models are
  martyr_1's; keep the thanks; say so if you redraw textures).

## Screenshots to take for 0.3.0

Your own, in game, 1920x1080 or wider, GUI scale 2 or 3, shaders off or mild. In order of importance (the first
four make the gallery's first row):

1. **A rally at the bell**: `/fairtrade rally demo` in daylight, villagers in a ring with placards up, children with
   flags running round. Caption: "The villagers' union rallies at the bell".
2. **The petition**: right-click the petition, sign on the line, take it with the signature drawn. Caption: "Sign
   the petition, or else".
3. **The trading screen with the price breakdown**: a cured villager at a good shop, the mouse over an offer
   (between its items) so the tooltip shows the discounts and the floor. Caption: "Every discount shows, but there
   is a floor".
4. **The demo street from above**: `/fairtrade demo`, high up, the 13 workshops and the bell.
5. **A smith at the anvil**: a weaponsmith mid-round, the sword in its hands, sparks or steam if you can catch them.
6. **The Special order button and the master's offer**: a master in a store, the button under the trades, then the
   dialog with Accept and Decline.
7. **The hand-over**: the master holding the order up with the enchanting sparkles, the neighbours looking at it.
8. **A picket round a cell**: a villager locked up, the picketers round it, one placard with your face.
9. **The breakout**: the cracks on the cell's glass or fence a moment before it breaks.
10. **Thanks**: villagers with flags round the bell and the giver in front of you; then the chat line after
    unwrapping the gift.
11. **The union tablet**, the chalk board, both pages: "My affairs" with the week's chart, a few causes and a
    petition in survival (words), and "Villagers" of a busy village (one tired, one locked up, one on sick leave). One
    more of "My affairs" in creative, with the numbers, if you like, and a short GIF of the board sliding up and being
    drawn in chalk. `TabletTest` takes `fairtrade_tablet_*` shots of all three to start from.
12. **The ledger album**: a profession page, and the village tab with the traders.
13. **A blueprint ghost**: half built, the list of materials in the corner.
14. **The market board**: a search for "Mending" with the librarian glowing.
15. **The laws screen** at a bell, and the settings screen open at the rallies section.
16. Optional: the iron golem walking up to you during a boycott, and the cartographer's trade with the tablet.

The pictures in docs/screenshots are from automated tests with the placeholder textures: fine for the README, not
for the gallery.

