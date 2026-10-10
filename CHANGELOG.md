# Changelog

## 0.3.0 (not released yet)

### Added
- Union rallies. A village holds it against a player who trades with its villagers kept locked up or in a boat,
  kills them, or works them into sick leave with a schedule they set. Enough of it, and the player is warned; the
  next working day (while they are in the game) the villagers rally at the bell, or picket the prisoner's cell, with
  placards up, and nobody in the village trades. It ends when the player puts things right (the villagers then think
  better of them), when somebody pays the union off at the bell (right-click it with 16 emeralds), or in the evening.
  Three rallies ignored, and the village boycotts that player for three days; other players trade as usual.
  Everything is in `rallies.*`, and it can be turned off.
- Children at rallies: the village's children run round the grown-ups waving little flags. A child that was free and
  is now locked up or in a boat counts twice a prisoner's against the player nearest to it (once a day); a child born
  in a cell or a breeder it can't get out of counts a little, once (breeders that let the children out cost nothing).
  The rally then demands the children out, and pickets their cell. `rallies.child_points`, `birth_points`,
  `children_join`.
- Placards show what the rally is about: a villager behind bars, children in a cage, a clock with too many hours, a
  gravestone, or a slogan (lower prices, a raised fist); now and then the culprit's own face, crossed out. The placard model is by
  martyr_1.
- Petitions. Before a rally, a villager near the player hands them a petition: a sheet with the demands (the
  prisoners by name and place, ticked off once let out) and a deadline. Right-click opens it; sign on the line at the
  bottom with the mouse, or refuse at the top right (Refuse, Sure? Yes), and the villagers answer "Well, that says it
  all." Signed, the rally waits two days: put things right by then and all is forgiven. A promise broken (the deadline
  missed, or new offence given) brings the rally at once and angrier: the payoff costs twice as much, ignoring it
  counts as two ignored rallies, the villagers chant about the broken word and hold up the player's face more often.
  The signed sheet keeps the signature. `rallies.petitions`, `petition_days`.
- Thanks: the other kind of gathering. While all is well in a village (nobody locked up or in a boat, children
  included, nobody working a longer day than `fair_work_hours`, nothing held against anybody), now and then (about one
  day in five) the villagers gather at the bell to thank the player who trades with them most (at least 24 trades
  since the last thanks), when that player is about the village. They stand round the bell waving little flags, look
  at the player and cheer; once they have gathered, come to the bell, and the one nearest to you walks up, makes a
  short speech, takes out a gift and hands it to you: a red bundle, tied up, that a right-click unwraps. Inside: 3
  emeralds, a flower and something more by luck (bread, pie, cookies, a cake, a lantern, golden carrots, a name tag,
  a spyglass...; now and then something rare: a golden apple, a diamond, a music disc). A gift with something rare in
  it feels heavier than it looks. The villagers think a little better of you after it. Not a festival: work stops only for a few minutes. Any offence calls it off;
  the next thanks waits a week. `rallies.thanks`, `thanks_chance`, `thanks_min_trades`, `thanks_cooldown_days`,
  `thanks_gift`.
- Rallies escalate. At a picket against a player who ignored a rally before, after half a minute round the cell one
  of the picketers goes up to it and breaks one soft block (wood, glass, a fence, a door, a trapdoor; never stone or
  obsidian), cracks spreading over it for a few seconds, or the boat the prisoner is kept in. The block drops as an
  item; the prisoner walks to the bell with the picket round it, and the rally is over as if its demand were met (the
  villagers just don't think better of the player for it). Only one block, and only with the `mobGriefing` game rule
  on: a stone cell or a wall two blocks thick stays as it is. `rallies.jailbreak`, `jailbreak_after`.
- The iron golem's warning. While a village boycotts a player, or after two rallies they ignored, the village's iron
  golem (not one a player built) walks up to them once a day and hits them once: about three hearts, never leaving
  less than four (with less, it only swings and holds back), with a hit's usual knockback. Never in creative or
  spectator mode, never on peaceful. Hit it back, and it fights you as golems do. `rallies.golem_warning`,
  `golem_after`.
- The ledger's village page, `/fairtrade inspect`, the market board and Jade show rallies, grievances and boycotts.
  The village page also says why no rally comes yet: waiting for working hours or for the player, a break after the
  last rally, how many ignored rallies are left before a boycott, or no villagers left at the bell.
- Operators: `/fairtrade rally [<bell>] [start <player> | petition <player> | thanks <player> | stop | forgive <player>]`;
  without a position, the nearest bell. `petition` plans a rally for tomorrow and hands the player its petition at
  once; `thanks` gathers the villagers to thank the player now, out of working hours too. `/fairtrade rally demo [force]` builds a rally to look at next to you: every placard picture,
  children with flags, a grown-up and a child in cells; it rallies against you at once and goes on till stopped.

## 0.2.1

### Fixed
- The Fabric jars of 0.2.0 crashed the game at startup (the mod's classes were listed under a wrong package). The
  NeoForge jars were fine; 0.2.1 changes nothing else.

## 0.2.0: first public version

Licensed under MIT.

Renamed to **Villager Union** (the mod id stays `fairtrade`, so worlds keep their data).

Built for Minecraft **26.2** and **26.3**, on Fabric and NeoForge: one jar per game version and loader.

### Added
- The trading screen shows how many more times each offer can be traded before it sells out, under its arrow
  (gold for the last one; `client.show_stock`).
- Village council: the owner of a bell adds friends who may change the laws and schedules too, and can hand the
  bell over or give it up. Nothing of it shows in a single player world.
- Bells can go to the council member seen last when the owner has been away `laws.auto_release_days` days (off by
  default). Operators: `/fairtrade laws release|clear <pos>`.
- Sick leave instead of death: an exhausted villager spends a day in bed and doesn't trade; a cleric with a shop
  nearby makes it pass twice as fast. Death from exhaustion is still there, off by default.
- Owned bells survive explosions and withers (`laws.explosion_proof_owned_bells`), and only the owner, the council
  and operators can break them (`laws.protect_owned_bells`).
- Who may set a villager's own schedule in a village without an owned bell: `laws.schedule_without_owner`
  (default: whoever set it first, and operators).
- Settings screen: `/fairtrade config`, or Configure in Mod Menu (optional).
- Jade tooltip for villagers: state, shop tier, price change, fatigue (optional).
- Tired villagers sigh, exhausted ones sweat, sick ones snore; shop signs click when they open or close. All of it
  can be turned off (`effects.*`).
- `/fairtrade debug perf [seconds]`: how much of the tick the mod takes.
- Switches for what may annoy: trade messages, chat tips, sick leave news (`messages.*`), fatigue separately from the
  laws (`laws.fatigue_enabled`), and the trading badge per player (`client.show_status_badge`).
- Bounds for the final price change (`pricing.min_multiplier`, `pricing.max_multiplier`).
- Settings screen: price changes and chances in percent, Gentle / Standard / Strict presets, Reset all; the most used
  sections come first.
- `/fairtrade inspect` and the ledger show the villager's schedule and fatigue; the market board shows sick leave.
- Shop tiers have names and a store is a real building: **Stall** (a workstation near the bell), **Shop** (roof,
  light, sign, chest, the trade's things), **Store** (walls, floor, windows, a door, a counter, many kinds of blocks,
  and the profession's signature items and every station of its work round, which it can't do without: water to
  quench in for the smiths, a campfire or smoker for a fisherman, an oven for a farmer, logs for a fletcher,
  cobblestone for a mason, a chest for a cartographer or a leatherworker...). They count within 8 blocks of the
  workstation, and for every shop around them: smiths side by side can share one forge. New rule conditions
  `floor`, `variety`, `enclosure`; `required_for` makes a condition a must for a
  tier, `from_tier` counts its points for that tier only, `grants_tier` makes a shop that tier when met. The houses
  and farms a village is built with are shops (`village_house`): 162 of 165 job sites in 25 generated villages.
- `/fairtrade demo` builds a street of workshops: a store for each of the 13 professions with every station of its
  trade, its villager always at work, the bell, the market board, a chest with the mod's items, a villager in a cell
  and one in a boat.
- Villagers stand behind the counter: with a wall behind the workstation, a working villager walks round to the
  free cell beside it with the wall at its back and stays there, instead of roaming around the workstation and
  climbing onto it (`stay_at_shop.behind_counter`).
- Villagers open fence gates: by default only those of their own shop (12 blocks around the workstation), so the gate
  in a counter lets them in and out while pens and farms keep them in; or every gate, or none as in vanilla
  (`shops.villagers_open_gates`, `shops.gate_radius`). The store's door is a wooden or copper door or a fence gate;
  iron doors don't count. Signs are
  looked for 5 blocks around, so a hanging sign over the entrance counts.
- Shops side by side don't share decoration: a bookshelf, a chest or a sign counts for the nearest shop only
  (halfway between, for both). Walls, windows and a door may serve two shops; a neighbour's workstation is no wall.
- Sending villagers with the ledger: Shift+right-click a workstation, then a villager. A jobless villager takes the
  job; one that already traded moves to a new workstation of its profession and keeps its offers. No other villager
  takes a workstation bound this way.
- Workstations that decorate a working villager's shop (a barrel as a librarian's storage) aren't taken by jobless
  villagers (`shops.protect_decor`).
- Shop owners: whoever placed a workstation may send villagers to it; the bell's owner and council manage all shops
  in their village unless `shops.village_owner_overrides_shops` is off. The ledger shows the owner.
- Leisure: villagers need to go out in their free time (to the bell, or 16 blocks from their shop and bed). A day or
  two indoors and a villager is bored (+10%), from the third day gloomy (+25%, restocks once a day, rests worse under
  a law). Shown on the trading badge, in the ledger and in Jade; angry particles over gloomy villagers. With and
  without laws; `leisure.*`, off with `leisure.enabled`.
- Village market: what players sell to villagers (sticks, wheat, paper...) goes to a warehouse at their village's
  bell, and the village uses a trade's worth of each good a day per three villagers. Stock for less than a day: the
  villagers ask a fifth fewer items; for three to five days: more, up to twice as many; for five: they buy none
  ("the warehouse is full: enough for 5 days"), until the village has used some. Prices follow each sale, in the
  middle of a trade too. Each day the village needs the one or two goods that run out first and pays 10% better for
  them; the market board shows the needs and the whole warehouse. No bell, no market. `market.*`, off with
  `market.enabled`.
- Mod icon.
- New ledger texture: a blue merchant's book with gold corners and an emerald, drawn to sit with the vanilla books.
- Villagers make what sells out: buy all of a villager's swords and it tells you to come back in a few minutes, it
  will forge more (write, catch, brew... each profession its own way). It makes them at its shop in its work hours,
  in 3 minutes in a store, 4 in a shop, 5 at a stall, each offer twice a day at most. Meanwhile vanilla's restocks
  don't bring back what it is making; they still refill its other offers. After the second time in a day, and for a
  villager without a shop, it is vanilla's restocks again. What villagers buy goes through the village market. `crafting.*`.
- Villagers at work: while making something, a villager goes round the stations of its trade with the work in hand
  and the sounds and particles of it (a weaponsmith: an ingot heated at the lava, hammer blows on the anvil with its
  arms going, again, a moment of steam in the water, the sword at the grindstone). One round takes the whole making
  time, each step about as long as the real work, and the villager holds up what it made at the end. The round
  follows what it makes: a diamond is cut and set, not heated, gold isn't quenched, chainmail starts as nuggets, a
  stone axe as cobblestone, cooked chicken as a chicken, a lantern is put together from the chest. Every
  profession has its round, with stations up to 10 blocks from the workstation; missing stations, or ones it can't
  get to, are skipped. The station it works at is its own meanwhile: players can't use it
  (`crafting.lock_stations`); a furnace, smoker, campfire or candles burn while it works there. Going round its
  stations, a villager is at its shop. Only while a player is near (`crafting.animations`).
- Stations decide what is made (`crafting.stations_matter`): without a key one, or one the villager can't get to (a
  forge for an iron sword, an oven for bread), it isn't made and the villager says why; without a lesser one it comes
  out worse (tools and armor worn by a quarter for each, marked in red, stacks a third fewer), until a restock or the
  next proper one. The ledger and `/fairtrade inspect` show what a villager can't make in its shop and what comes out
  worse.
- Villagers share stations: a smith that finds the forge in use takes another lava cauldron or waits its turn, so two
  never work at one anvil.
- Special orders: a smith, librarian, cartographer, fletcher or mason that becomes a master (level 5) says so over the
  hotbar, with sparkles, and from then on its trading screen has a Special order button. The master names its terms
  in its own words ("Sure? I take 24 now and 24 later, and I'll be busy with it for 3 days"), with how the price comes
  about, and you accept or decline. It takes orders in a store with the key stations of its trade (else the button
  is greyed out and says what is missing); players without the mod on their client get the order as its last trade,
  as before. Accepted, it works on the order for 3 days of its work hours, with a short break after each round of the
  work. It trades only on its breaks and out of its work hours, and then only its first level's offers; else it says
  it is busy and to come at a break. The ticket and the rest of the price get something better than any trade (3 to 5
  enchantments on diamond gear, books at the highest levels, maps to mansions and monuments, strong arrows, fine
  stone), good, excellent or a masterwork: the master holds it up with enchanting sparkles and sound, the villagers
  about turn to look, and a moment later it hands it over, and only then do you see what it is. A tired or gloomy
  master makes fewer masterworks; a missing station makes it a step worse. `orders.*`, `orders.break_minutes`.
- A price floor. Vanilla's discounts (curing a zombie villager, reputation, Hero of the Village) and the mod's own
  (a good shop, a content villager) all add up and show, but no price drops below 30% of its base price; for a
  villager kept locked up or in a boat, or overworked, not below 55%, so curing a villager and keeping it in a cell no
  longer buys things for nothing. The order's price has the same discounts and floor. Hover over an offer (away from
  its items) for how its price comes about: the base price, each discount and markup, demand, the floor and the price
  now. `pricing.price_floor`, `pricing.price_floor_mistreated` (0% for vanilla's prices).
- Villagers don't climb onto workstations, anvils, cauldrons, chests, bells and the like any more: their paths go
  round them.
- Blueprints in the ledger book: buildings for shops with a plan to go through layer by layer and the materials they
  take (with how many of each you carry). They come from the mod, data packs (`data/<namespace>/fairtrade/blueprints`)
  and the server's folder `config/fairtrade/blueprints`: a structure block's `.nbt` or a Litematica `.litematic`,
  older versions updated on loading, an optional `.json` for the name, author, profession and tier. Operators save a
  building with `/fairtrade blueprint save <name> <from> <to>`. The mod comes with a workshop for each of the 13
  professions (tier 3 stores with every station of the trade, the ones of the demo) and a small library.
  `blueprints.enabled`, `blueprints.max_size`.
- Blueprint ghosts: the book shows a blueprint in the world as a see-through ghost that follows the crosshair
  (right-click puts it down, left-click turns it), then counts what is built into it and frames wrong blocks in red.
  Layers as in Litematica: all, only one or up to one (Home), Page Up and Page Down move the layer, a finished layer
  gives way to the next, K jumps to the next layer to build. N and the arrow keys move the ghost along an axis. A
  list in the top right corner shows what the layers shown still need (M slides it away). A finished building's
  ghost goes away (`client.hide_finished_ghost`). J shows the ghost to others: everyone, or the players you pick,
  to build one house together; they see it with your layers and as you move it (`blueprints.share_ghosts`).
- Build it now: in creative mode the book builds a blueprint where its ghost stands, block by block and layer by
  layer in about 5 seconds (`blueprints.build_seconds`, 0 for at once); each player can switch to all at once in the
  book, under Build it now (`client.animated_build`), lighter on a slow computer
  (`blueprints.build_now`: anyone in creative, operators, nobody).
- New models for the market board (a notice board on a post with notes pinned to it) and the shop sign (a chalk
  board on a chain). The shop sign now hangs under a block, like a lantern, and falls when that block goes; it
  shows OPEN or CLOSED on both sides and has no collision.
- The ledger opens as an album on a right-click in the air: a guide with contents, and a page per profession with a
  photo of the villager, its workstation, what its shop needs (points, what only a store counts, what a tier can't
  do without), what a better shop gives and every trade by villager level. Turn pages with the arrows, the mouse
  wheel or the arrow keys; it opens where it was left and shrinks to fit small screens. The village tab: the bell
  (owner, council, working day), the warehouse and today's needs, and the traders nearby with a page each (photo,
  level, shop, state, fatigue, mood, the shop report, current offers). Right-clicking a villager with the ledger
  opens its page (players without the mod still get the report in chat).

### Fixed
- Villagers restocked far more than twice a day: vanilla takes ten minutes since a restock for a new day, so the
  count started again and sold-out goods came back for free besides. Now twice a calendar day, the second half a
  working day after the first, and the free refill once, when the day turns (`crafting.restocks_on_schedule`).
- Villagers got tired without any laws when players slept through the night or the clock was stopped; fatigue now
  follows the in-game clock and only builds up under a law.
- Offers an exhausted villager mixed up could stay sold out after a crash.
- An exhausted villager at its workstation could restock in the middle of a trade and so undo its mixed-up offers;
  it restocks after the trade now.
- A wandering trader's price change could add up after a crash (only with `affect_wandering_trader`).
- `/fairtrade demo` built over whatever was there; now it refuses unless forced, and doesn't duplicate its villagers.
- The market board could be asked to highlight any villager in range.
- Saved data now carries a format version.
- The settings screen changed the settings from the render thread while the server thread was using them.

## 0.1.0: private

Fair prices by villager state, shop tiers from datapack rules, trading badge, Merchant's Ledger, Shop Sign, stay at
the shop, market board, labor contract, advancements, village laws with fatigue, `/fairtrade demo`.
