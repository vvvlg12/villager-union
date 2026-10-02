<!--
Modrinth project page for Village Guilds. Paste everything below the line into the "Description" field.

Project settings to fill in on Modrinth:
- Name: Village Guilds
- URL: village-guilds
- Summary: Villagers trade fairly at a proper shop and overcharge from a boat or a 1x1 cell. Decorated shops, a market board, labor contracts and village laws.
- Categories: Economy, Game Mechanics, Utility (and "Mobs" if you want a fourth)
- Environment: Client and server (required on the server; on the client for the screens, blocks and items)
- License: MIT
- Version upload, four files from build/libs, one Modrinth version each (Modrinth ties a file to its loaders and
  game versions):
  - village-guilds-fabric-0.2.0+26.2.jar: game version 26.2, loader Fabric
  - village-guilds-fabric-0.2.0+26.3.jar: game version 26.3, loader Fabric
  - village-guilds-neoforge-0.2.0+26.2.jar: game version 26.2, loader NeoForge
  - village-guilds-neoforge-0.2.0+26.3.jar: game version 26.3, loader NeoForge (NeoForge for 26.3 is a beta)
  Dependencies: Fabric API (required, Fabric files only), Mod Menu (optional, Fabric), Jade (optional)
- Gallery: the pictures in docs/screenshots

Modrinth rules on generative AI (modrinth.com/legal/rules, section 6, August 2026) apply to this project:
- The code and the placeholder textures were made with an AI assistant (Claude); the ledger
  texture is the assistant's draft, finished by vvvlg in Aseprite (vvvlg redrew the emerald). The
  "Contains AI-generated content" disclosure must be set.
- Icons and gallery images may not be created by or derived from generative AI. The icon (docs/icon.png, 512x512,
  the same picture as the mod's icon.png) is vvvlg's: a boat under a ban sign, made from an in-game render; the
  assistant only padded it to a square and scaled it.
- Projects whose contents are primarily or entirely AI output may not be published publicly. Read the rules
  and decide before uploading; don't hide how the mod was made.
- Screenshots: take your own in game (ideally after redrawing the textures); the ones in docs/screenshots are
  from automated tests and show the assistant's placeholder textures.
- Adjust "How it was made" below to what is true when you upload (e.g. if you redrew the textures).
-->

# Village Guilds

**Stop trading with villagers in boxes. Build them a market.**

Villagers trade fairly when they are *at work*: at their own workstation, in a proper shop, during work hours.
Shove one into a boat or a 1x1 cell and it overcharges, or refuses to trade at all. Decorate a shop and it earns a
tier, a small discount and a villager that levels up faster.

The mod doesn't ban trading halls. It makes a real market with stalls worth more than a basement full of prisoners,
and it solves the reason people build those basements: finding the librarian with the right book.

## What you get

**Fair prices.** The price depends on how the villager is doing: at its shop (normal, or cheaper at a good shop),
away from it (+25%), after hours (+50%), without a shop (+50%), locked in (+100%), in a boat (refuses). Vanilla
discounts still apply on top, and nothing is ever baked into the offers. A colored line over the trading screen
tells you why.

**Shops with tiers.** A workstation near the village bell is a shop. Theme blocks raise its tier: bookshelves and
candles for a librarian, an anvil and a grindstone for a smith, hay for a farmer, and so on. Tier 2 and 3 shops trade
a bit cheaper and level their villager up 25% / 50% faster. All rules are datapack JSON.

**Merchant's Ledger.** Right-click a villager or workstation to see what the shop has and what it lacks, with the
shop area outlined in particles.

**Shop Sign.** OPEN or CLOSED depending on whether the shopkeeper is at work. Gives a redstone signal while open,
and a comparator reads the shop tier: build an "open" lamp, a door, a whole market display.

**Market board.** Every trader in the village on one screen: profession, shop tier, open or closed, distance,
direction and all offers, enchanted books spelled out. Search for "Mending", click the librarian, and it glows.

**Labor contract.** Hire a villager for a few emeralds: it follows you like a pet, teleports after you, never gets
into a boat, and settles down when it claims a new workstation. The humane way to move villagers.

**Village laws.** Set the working day at the village bell: wake up, work hours, bedtime. The first player to set
laws owns the bell, with a village council of friends. Overworked villagers get tired (prices up), exhausted (they
mix up their goods) and finally go on sick leave for a day; a cleric nearby gets them back sooner. Villagers without
laws never get tired. A Work Schedule sets the hours of one villager.

**Leisure.** Villagers need to get out in their free time, to the bell or away from their shop and bed. Kept indoors
they get bored (a bit dearer), and after a few days gloomy (dearer, restock once a day). One walk puts them right, so
a bed in the shop and a villager that never leaves it stops paying off.

**Village market.** What you sell to villagers goes to a warehouse at the village bell, and the village uses it up
day by day. Short of a good, villagers pay better; flooded, worse, and once full they don't buy it for a few days.
Each day the village needs a couple of goods, shown on the market board. No more selling one item forever.

**Showcase.** `/fairtrade demo` builds a small market around you with every feature labeled on signs.

## Compatibility

- Minecraft 26.2 and 26.3, on Fabric (requires Fabric API) or NeoForge.
- Optional: **Mod Menu** on Fabric (settings screen; on NeoForge it is the Config button in the mod list; `/fairtrade config` opens it anywhere), **Jade** (villager state, shop tier, price and fatigue at a glance).
- Server side: install on the server. With `register_content: false` in the config, players without the mod can
  join too: prices and messages work, blocks and items are off.
- Iron farms, breeding, raids, restocking and zombie curing work as in vanilla (laws only change the villagers you
  put under them; a villager kept from going out for days restocks once a day). Wandering traders are left alone
  by default.
- Everything is configurable in `config/fairtrade.json`, with `/fairtrade config` or through Mod Menu.

## How it was made

The code was written with an AI assistant (Claude) following my design: I came up with the features, made the
decisions and tested everything in game with friends. The ledger texture started as the assistant's draft and I
finished it in Aseprite; the icon, a boat under a ban sign, is mine; the other textures: see
the project gallery.

## Differences from similar mods

- *Find My Villager* remembers villagers you have already opened; the market board here lists every trader
  around it without visiting them, and shows whether their shop is open.
- *Villager Rebalance* fights reroll and curing exploits; Village Guilds changes prices by where and how the
  villager works, and adds shops, the board, contracts and laws.

---

## По-русски

**Гильдии деревни**: жители торгуют честно, когда они на работе: у своего верстака, в нормальной лавке, в рабочее
время. Житель в лодке или клетке 1×1 торгует втридорога или отказывается. Украшенная лавка получает уровень,
небольшую скидку и быстрее растит мастера. Доска объявлений показывает всех торговцев деревни с поиском по книгам,
трудовой договор позволяет перевести жителя без лодки, а законы у колокола задают рабочий день, с усталостью и
больничным. Настройки лежат в `config/fairtrade.json`, командой `/fairtrade config` или через Mod Menu.
