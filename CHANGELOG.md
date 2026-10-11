# Changelog

## 0.3.0: the villagers' union

For Minecraft **26.2** and **26.3**, on Fabric and NeoForge. Worlds from 0.2 load as they are.

### New
- **Rallies.** Trade with villagers kept in a cell or a boat, hit them, kill them or work them into sick leave, and
  their village holds it against you (a hit is a point, once a day for each villager). Push it far enough and the next
  working day the villagers rally: at the bell, or round the prisoner's cell, and nobody in the village trades with
  anyone. Put things right and the rally ends (the villagers like you better for it), or pay the union off:
  right-click the bell with 16 emeralds. Ignore three rallies and the village boycotts you for three days; other
  players trade as usual.
- **Placards.** The villagers hold up what the rally is about: a villager behind bars, children in a cage, a clock
  with too many hours, a gravestone, a slogan, now and then your own face, crossed out. The placard model is by
  martyr_1.
- **Children** run round the rally waving little flags. A child locked up counts double, and the rally demands the
  children out and pickets their cell. A breeder that lets the children out costs nothing.
- **The petition.** Before a rally, a villager hands you a sheet with the demands and a deadline. Sign it with the
  mouse and you have two days to put things right; refuse, and the villagers say "Well, that says it all". Break a
  signed promise and the rally comes at once, and angrier.
- **A rally of thanks.** When all is well in a village (nobody locked up or overworked, nothing held against
  anybody), now and then the villagers gather at the bell to thank the player who trades with them most. Come to the
  bell: one of them makes a short speech and hands you a wrapped gift. Unwrap it for emeralds, a flower and
  something by luck, now and then something rare.
- **Breaking out.** Ignore a rally for a prisoner, and at the next one the picketers break an opening in the cell:
  one soft block, or both blocks of a soft wall two blocks high (wood, glass, a fence, a door, a trapdoor, never stone
  or obsidian), or the boat the prisoner sits in. Blocks and boat drop as items. The prisoner walks to the bell and
  the rally is over. Only with the `mobGriefing` game rule on.
- **The iron golem's warning.** During a boycott, or after two ignored rallies, the village's iron golem walks up to
  you once a day and hits you once: about three hearts, never below four. Not in creative or spectator mode, not on
  peaceful. Hit it back and it fights you as golems do.
- **A price floor.** Every discount still adds up (a cured zombie villager, reputation, Hero of the Village, a good
  shop), but no price drops below 30% of the base one, and below 55% for a villager kept locked up or overworked.
  Curing a villager and keeping it in a cell no longer buys things for nothing. Hover over an offer (away from its
  items) to see how its price comes about.
- **Special orders on a signed form.** A villager that becomes a master says so over the hotbar. Its trading screen
  gets a Special order button, which opens a paper form: who makes it and what, the price now and on collection (the
  price floor counted), the days of work and the terms. Sign at the bottom with the mouse and the order is placed, or
  refuse at the top right. The ticket keeps the terms and your signature: right-click it any time to read it, with the
  days left or "Ready, come and collect it!". Hand it to the master and the form opens again to sign "Received";
  then the master holds the thing up with enchanting sparkles, the villagers about turn to look, and it hands it
  over. The ticket stays with you, stamped DONE, both signatures on it. While it works on the order the master takes
  a short break after each round of work and trades its simplest goods then. Players without the mod on their client
  still get the order as the last trade, and its form as text in the chat.
- **The union tablet.** A cartographer of level 2 sells it for about 8 emeralds. Right-click it and a slate board
  in a wooden frame slides up, and the page is drawn on it in chalk, with a quiet scratch (a click or a key shows it
  at once). "My affairs": a chart of the last week of what the village at the nearest bell held against you, with the
  levels it grumbles and rallies from in red; the causes (cells, boats, overwork, killings, children) as little
  pictures with hatched bars; the petition, ignored rallies and a boycott in short lines. "Villagers": a chalk head for
  each villager with its job, how tired it is as a hatched bar, bars over one locked up or kept in a boat, a red cross
  over one on sick leave. In survival it speaks in words ("grumbling a little", "a rally soon", "very tired"); in
  creative it shows the numbers.
- **The tablet's detail page.** "More", in chalk under the page, grows the board to nearly the whole screen and draws
  the village's attitude over the last two weeks: every offence, rally, petition, boycott and forgiveness is a point
  on the line, the line going down in red where things got worse and up in green where they got better, the grumbling
  and rally levels dashed in red near the bottom, and an arrow by the last point says whether it is getting better,
  worse or staying level. Put the mouse on a point and a chalk bubble says what it was ("Traded with a librarian
  locked up ×3") and what it cost: sticks counted in fives in survival, the number in creative. Under the chart the
  journal by day, the newest first; click a line to ring its point. "Back" brings the short page back.
- The ledger's village page, `/fairtrade inspect`, the market board and Jade show rallies, grievances, boycotts and
  thanks, and the village page says why no rally comes yet.
- Operators: `/fairtrade rally [<bell>] start|petition|thanks <player>`, `stop`, `forgive <player>`, `debug` (why
  the picketers don't break the cell open or the golem doesn't come, or what they are doing now), and
  `/fairtrade rally demo` to see a rally next to you.

### Changed
- Special orders are no longer the master's last trade (for players with the mod) but the button and a form to
  sign, and a master working on one trades on its breaks instead of not at all. The ticket has its own picture (with
  the mod's content on).
- The price of a special order has the same discounts and floor as any trade.

### Fixed (found while playing the 0.3.0 builds)
- A villager walled in only at face height (glass panes, iron bars or chains round its head, nothing at its feet)
  didn't count as locked up. Now the villager's body has to fit through, so it does; one that can really walk out
  still doesn't.
- The picketers didn't break the most common cell, a 1x1 of glass or planks two blocks high: one block was no way
  out, so they gave up. They now break both blocks of one side. A picketer that can't get right up to the cell (a
  crowded hall, a boat on the water) works from where it got to.
- Villagers in boats were never let out.
- The iron golem's warning: the day was spent the moment a golem set off, so a golem held up on the way (a path
  round a wall, its own wandering) never came back that day; and only golems the village spawned itself counted.
  Now the day counts once it has hit, a walk that came to nothing is tried again a couple of minutes later, the path
  is made anew every second, and a golem a player built near the village goes when the village has none of its own.

### Settings
New in `config/fairtrade.json` and on the settings screen (`/fairtrade config`):
- `rallies.*`, a new section: `enabled`; points for each offence (`prisoner_points` 3, `killing_points` 5,
  `overwork_points` 3, `child_points` 6, `birth_points` 1) and `threshold` 10 for a rally; `forgive_per_day` 1;
  `cooldown_days` 3; `payoff` 16 emeralds; `boycott_after` 3 rallies and `boycott_days` 3; `fair_work_hours` 8;
  `children_join`, `chants`; `petitions`, `petition_days` 2; `thanks`, `thanks_chance` 20 days in a hundred,
  `thanks_min_trades` 24, `thanks_cooldown_days` 7, `thanks_gift` 3 emeralds; `jailbreak`, `jailbreak_after` 1;
  `golem_warning`, `golem_after` 2; `hit_points` 1 (hitting a villager, once a day for each villager).
- `pricing.price_floor` 30% and `pricing.price_floor_mistreated` 55%; 0% leaves the prices to vanilla.
- `orders.break_minutes` 1: the master's break after each round of work on an order.
- `rallies.tablet` (on) and `rallies.tablet_price` 8: the union tablet and what the cartographer asks for it.
- The Gentle, Standard and Strict presets now also set the price floor and how strict the union is (the points for
  each offence, when a rally comes, the payoff, the boycott, when the picketers break a cell open and when the golem
  comes). They never switch anything on or off.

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
- Special orders: a master (level 5) smith, librarian, cartographer, fletcher or mason in a store offers an order as
  its last trade, half the price for a ticket. It works on it for 3 days of its work hours, selling nothing meanwhile;
  the ticket and the rest of the price get something better than any trade (3 to 5 enchantments on diamond gear,
  books at the highest levels, maps to mansions and monuments, strong arrows, fine stone), good, excellent or a
  masterwork, and what it is shows only then. A tired or gloomy master makes fewer masterworks; a missing station
  makes it a step worse. `orders.*`.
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
