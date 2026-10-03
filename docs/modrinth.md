<!--
Modrinth project page for Village Guilds. Paste everything below the line into the "Description" field.

Project settings to fill in on Modrinth:
- Name: Village Guilds
- URL: village-guilds
- Summary: Villagers trade fairly in real shops, not in boxes. Shops with tiers, villagers forging what sells out at their stations, special orders from masters, blueprints, a market board and village laws.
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
- Gallery: your own screenshots from the game (the demo street, a smith at the anvil, the ledger album, a blueprint ghost)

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
- Adjust "How it was made" below to what is true when you upload: put the friend's nick in place of FRIEND_NICK
  (or drop that sentence if the models go), and say so if you redraw textures.
-->

# Village Guilds

**Stop trading with villagers in boxes. Build them a market.**

Villagers trade fairly when they are *at work*: at their own workstation, in a real shop, during work hours. Shove
one into a boat or a 1x1 cell and it overcharges, or refuses to trade at all. Build it a proper shop and it trades
cheaper, levels up faster, makes what sells out right in front of you and, as a master, takes special orders for
gear no trade gives.

The mod doesn't ban trading halls. It makes a real market worth more than a basement full of prisoners, and it
solves the reason people build those basements: finding the librarian with the right book.

## What you get

**Fair prices.** The price depends on how the villager is doing: at its shop (normal, or cheaper at a good one),
away from it (+25%), after hours (+50%), without a shop (+50%), locked in (+100%), in a boat (refuses). Vanilla
discounts still apply on top, and nothing is ever baked into the offers. A colored line over the trading screen
tells you why.

**Stall, Shop, Store.** A workstation near the village bell is a stall. A roof, light, a sign, a chest and the
trade's own things make it a shop; a real building with walls, windows, a door, a counter and every station of the
trade makes it a store. Better shops trade cheaper and level their villager up 25% / 50% faster. Smiths side by
side can share one forge. All rules are datapack JSON.

**Villagers at work.** Buy out a weaponsmith's swords and it goes to forge more: it heats an ingot at the lava,
hammers it on the anvil, quenches it with a hiss of steam and sharpens it at the grindstone, with the sword in its
hands at the end. Every profession has its round: a librarian writes at its lectern, a fisherman fishes and smokes
the catch, a butcher cuts meat on the chains. A few minutes later the swords are back for sale.

**Stations matter.** No forge, no iron sword: the villager says what its shop lacks. No grindstone, and the sword
comes out dull, with less durability and a red line saying why. The ledger lists what each villager can't make.

**Special orders.** A master in a store takes an order for half the price and a ticket, then works on it for three
days and sells nothing meanwhile. Bring the ticket back: diamond gear with three to five enchantments, a book at the
highest levels, maps to a mansion or a monument... Good, excellent or a masterwork, and you only see which when you
collect it. A tired master makes fewer masterworks.

**Merchant's Ledger.** Right-click a villager or workstation to see what the shop has and what it lacks. Right-click
the air for an album: a page per profession with its trades and what its shop needs, the village with its traders,
and blueprints.

**Blueprints.** A workshop for each of the 13 professions comes with the mod, plus your own structure files and
Litematica schematics. Place a see-through ghost in the world, build it layer by layer with a list of what is still
missing, or build it at once in creative.

**Shop Sign and Market Board.** The sign shows OPEN or CLOSED, gives a redstone signal while open, and a comparator
reads the shop tier. The board lists every trader in the village: profession, shop, open or closed, all offers,
enchanted books spelled out. Search for "Mending", click the librarian, and it glows.

**Village market.** What you sell to villagers goes to a warehouse at the village bell, and the village uses it up
day by day. Short of a good, villagers pay better; flooded, worse. No more selling one item forever.

**Village laws and leisure.** Set the working day at the bell. Overworked villagers get tired, then go on sick leave;
villagers kept indoors get bored and gloomy. Without laws, villagers never get tired.

**Labor contract.** Hire a villager for a few emeralds: it follows you like a pet and settles at a new workstation.
The humane way to move villagers.

**Showcase.** `/fairtrade demo` builds a street of 13 workshops around you, every villager at work.

## Compatibility

- Minecraft 26.2 and 26.3, on Fabric (requires Fabric API) or NeoForge.
- Optional: **Mod Menu** on Fabric (settings screen; on NeoForge it is the Config button in the mod list;
  `/fairtrade config` opens it anywhere), **Jade** (villager state, shop tier, price and fatigue at a glance).
- Server side: install on the server. With `register_content: false` in the config, players without the mod can
  join too: prices and messages work, blocks and items are off.
- Iron farms, breeding, raids, restocking and zombie curing work as in vanilla. Wandering traders are left alone
  by default.
- Everything can be turned off or tuned in `config/fairtrade.json`, with `/fairtrade config` or through Mod Menu.

## How it was made

The code was written with an AI assistant (Claude) following my design: I came up with the features, made the
decisions and tested them in game. The icon, a boat under a ban sign, is mine. The ledger texture started as the
assistant's draft and I finished it in Aseprite. The market board and shop sign models are by FRIEND_NICK. The other
textures are the assistant's placeholders.

## Differences from similar mods

- *Find My Villager* remembers villagers you have already opened; the market board here lists every trader
  around it without visiting them, and shows whether their shop is open.
- *Villager Rebalance* fights reroll and curing exploits; Village Guilds changes prices by where and how the
  villager works, and adds shops, crafting, orders, the board, contracts and laws.

---

## По-русски

**Гильдии деревни**: жители торгуют честно, когда они на работе: у своего верстака, в настоящей лавке, в рабочее
время. Житель в лодке или клетке 1×1 торгует втридорога или отказывается. Ларёк, лавка, магазин: чем лучше
постройка, тем дешевле товар и быстрее растёт мастер. Распроданное житель делает заново у тебя на глазах: кузнец
греет слиток в лаве, куёт на наковальне, закаляет и точит. Без станций товара нет или он выходит хуже. Мастер в
магазине принимает особые заказы, и что выйдет, видно только при получении. В моде есть гроссбух с альбомом
профессий и чертежами 13 мастерских, доска объявлений с поиском по книгам, вывеска, общий склад деревни, законы с
усталостью и больничным, трудовой договор. Всё настраивается: `/fairtrade config` или Mod Menu.
