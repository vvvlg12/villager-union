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
- Version upload, six files from `Готовый мод/<version>`, one Modrinth version each (Modrinth ties a file to its loaders and
  game versions):
  - villager-union-fabric-0.3.3-mc26.2.jar: game version 26.2, loader Fabric
  - villager-union-fabric-0.3.3-mc26.3.jar: game version 26.3, loader Fabric
  - villager-union-fabric-0.3.3-mc1.21.1.jar: game version 1.21.1, loader Fabric
  - villager-union-neoforge-0.3.3-mc26.2.jar: game version 26.2, loader NeoForge
  - villager-union-neoforge-0.3.3-mc26.3.jar: game version 26.3, loader NeoForge (NeoForge for 26.3 is a beta)
  - villager-union-neoforge-0.3.3-mc1.21.1.jar: game version 1.21.1, loader NeoForge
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
  martyr_1's, the rich village houses `_gerostray_`'s; keep the thanks; say so if you redraw textures).

## Screenshots to take for 0.3.0

Your own, in game, 1920x1080 or wider, GUI scale 2 or 3, shaders off or mild. In order of importance (the first
four make the gallery's first row). How to get each scene quickly (operator commands, in creative):

1. **A rally at the bell.** `/time set 3000`, then `/fairtrade rally demo`: a ring of villagers with every placard,
   children with flags, a grown-up and a child in cells. Caption: "The villagers' union rallies at the bell".
2. **The petition.** Stand near a bell with a few villagers, `/fairtrade rally ~ ~ ~ petition @p` (or the bell's
   coordinates), right-click the sheet, sign on the line and take it with the signature drawn. Caption: "Sign the
   petition, or else".
3. **The special order form.** `/fairtrade demo`, then make the weaponsmith a master:
   `/data merge entity @e[type=villager,limit=1,sort=nearest] {VillagerData:{level:5}}` while next to it. Open its
   trades, press Special order, sign at the bottom before you press Sign. Caption: "Sign the order".
4. **The trading screen with the price breakdown**: a librarian in the demo street, the mouse over an offer (between
   its items) so the tooltip shows the discounts and the floor. Caption: "Every discount shows, but there is a floor".
5. **The demo street from above**: `/fairtrade demo`, high up, the 13 workshops and the bell.
6. **A smith at the anvil**: buy out the demo weaponsmith's swords and watch it forge, the sword in its hands.
7. **The ticket and "Received".** Right-click the order ticket for the form with the days left. To get to the
   collection fast, set `orders.work_days` to 0.05 in `/fairtrade config`; then give the ticket to the master, sign
   "Received", and catch the master holding the thing up with the enchanting sparkles, the neighbours looking.
   Afterwards the ticket reads "DONE" in green.
8. **A picket round a cell**: wall a villager into a 1x1 glass cell next to the bell, trade with it, then
   `/fairtrade rally ~ ~ ~ start @p`. Placards up, one with your face now and then.
9. **The breakout**: `/gamerule mobGriefing true`, let one rally end ignored (`/time add 7000`), start another with the
   same command, and catch the cracks on the cell's glass a moment before it breaks.
10. **Thanks**: `/fairtrade rally ~ ~ ~ thanks @p` in working hours: villagers with flags round the bell and the giver
    in front of you; then the chat line after unwrapping the gift.
11. **The union tablet**: `/give @p fairtrade:union_tablet` (or buy it from a level 2 cartographer) near a village
    with a few grievances. "My affairs" with the week's chart in survival, "Villagers" of a busy village, then More:
    the two-week line with a bubble over a point (`TabletTest` takes `fairtrade_tablet_*` shots of all of them to
    start from).
12. **The iron golem's warning**, optional: get boycotted (three ignored rallies) in survival with a golem nearby;
    `/fairtrade rally ~ ~ ~ debug` says what keeps it.
13. **The ledger album**: a profession page, and the village tab with the traders.
14. **A blueprint ghost**: half built, the list of materials in the corner.
15. **The market board**: a search for "Mending" with the librarian glowing.
16. **The laws screen** at a bell, and the settings screen open at the Rallies section.
17. **Speech bubbles**: a villager's line over its head (open a trade with a villager away from its workstation), and
    a rally's chant in red, ideally a chorus (`rallies.chant_seconds` 2 makes them come often).
18. **The advancements tab**: "Villager Union" with a few done.

The pictures in docs/screenshots are from automated tests with the placeholder textures: fine for the README, not
for the gallery. The client tests take ready-made shots to compare with: `fairtrade_order_form`,
`fairtrade_order_ticket`, `fairtrade_order_receipt` (`OrdersTest`), `fairtrade_petition*` and `fairtrade_rally_*`
(`RallyTest`), `fairtrade_tablet_*` (`TabletTest`), `fairtrade_speech_bubble`, `fairtrade_rally_chant` and
`fairtrade_advancements` (`AdvancementsTest`).
