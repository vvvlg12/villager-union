# Villager Union

**Villagers trade fairly when they are at work.** A villager at its workstation, in a proper shop, during work
hours sells at the normal price. Kept in a boat or a 1x1 cell, it overcharges or refuses to trade, and its village
holds it against you: the villagers' union rallies at the bell. Decorated shops earn tiers and a small discount, a
market board shows who sells what in the whole village, and the village bell sets the working day.

The mod doesn't forbid trading halls. It makes a decent market with real stalls worth more than a basement full
of villagers in boxes.

For Minecraft Java **26.2**, **26.3** and **1.21.1**, on **Fabric** and **NeoForge** (one jar per game version and loader).

![Market](docs/screenshots/market.png)
<!-- screenshot: the /fairtrade demo market from above -->

## Features

### Fair prices
The price depends on how the villager is doing when you open the trade:

| State | Default |
|---|---|
| At its shop, work hours | tier 1: normal, tier 2: −5%, tier 3: −10% |
| Away from the shop | +25% |
| Off hours | +50% |
| No shop (tier 0) | +50% |
| Locked in (1x1 cell) | +100% |
| In a boat or minecart | refuses to trade |

The change stacks on top of vanilla discounts (reputation, curing, Hero of the Village), is removed when the trade
closes, and is never saved into the villager's offers. A colored line over the trading screen tells you why.

All discounts add up and show, but there is a **price floor**: no price drops below 30% of its base price, and below
55% for a villager kept locked up, in a boat or overworked, so a cured villager in a cell doesn't sell for nothing
(`pricing.price_floor`, `pricing.price_floor_mistreated`; 0% for vanilla's prices). Hover over an offer, away from
its items, for how its price comes about: the base price, curing, reputation, the hero, the shop, demand, the floor.

![Trading badge](docs/screenshots/badge.png)
<!-- screenshot: trading screen with the green "At the shop (tier 3, -10%)" line -->

### Shops and tiers
Three tiers:

1. **Stall**: a workstation with the village bell nearby.
2. **Shop**: a stall done up with a roof, light, a sign (hanging signs too), a chest and the trade's own things (bookshelves and candles
   for a librarian, an anvil and a grindstone for a smith, hay for a farmer...).
3. **Store**: a real building (walls, a floor, windows, a door or gate villagers can open, a counter, many kinds of blocks) with the
   profession's signature items and every station of its work round (below), which a store can't do without: a library of 12
   bookshelves, ice and chains for a butcher, lava, an anvil and water to quench in for a smith, a field, hay and an oven for a
   farmer, water and a campfire or smoker for a fisherman, a target and logs for a fletcher, cobblestone to cut for a mason, and
   so on. The stations of the trade count within 8 blocks of the workstation, and for every shop around them: smiths
   side by side can share one forge. Other decoration counts nearer, for the nearest shop only (windows and a door may
   serve two). A library is no forge: its bookshelves count for the nearest librarian only.

The houses and farms a village is built with are shops as they stand (a house while its roof is there); otherwise
the building counts for a store only. Shops and stores give a small discount
and **level the villager up faster** (×1.25 / ×1.5 experience). A village house as it stands only gives the faster
levels: the discount is for what is built for the shop (setting `pricing.village_house_discount` brings it back). The ledger lists what is there, what is missing and
what is a must. Rules for every profession live in a datapack and reload with `/reload`.

**Market map and redstone:** right-click the market board with an empty map for a map of the village with an icon on
every shop (a book for a librarian, a fish for a fisherman...). A comparator by the board reads how many shops are open; one by a bell, the time of the village's day
(1 free time, 2 work, 3 gathering, 4 sleep, 5 day off, 6 market).

**Showcase:** a block (glass panes, an emerald and planks) for the front of a shop. It takes the look of the shop's
trade (a glass case of books for a librarian, ice for a butcher, hay for a farmer, a rack for the smiths...) and shows
up to three things the shopkeeper sells. The goods are only drawn: nobody can take them. The shopkeeper lays them out
in the morning and packs them in the evening; the shops of the rich villages have one by the door. A showcase counts
as a counter for the shop rules, and the creative tab has one in each trade's look.

Everything of the mod is on its own **creative tab**, "Villager Union", and every item says in a grey line under its
name what it is for.

**Shop competition:** shops of the same trade at one bell bring each other's prices down, 3% for each rival, 10% at
most, while their keepers are at work there (a librarian locked in a cage is no rival). A market street pays better
than a cellar. The trade badge shows the rivals, `/fairtrade inspect` the discount (settings under shops).

With a wall behind the workstation, the villager **stands behind its counter** to work, customers in front of
it, instead of roaming around the workstation and climbing onto it (`stay_at_shop.behind_counter`). Villagers open
the fence gates of their own shop, such as a gate in the counter; pens and farms fenced with gates farther away
still keep them in (`shops.villagers_open_gates`: always, own shop, never; `shops.gate_radius`).

- **Merchant's Ledger** (book + emerald): right-click a villager or workstation for a report of what the shop has
  and what it is missing, with particles marking the shop area. **Shift+right-click a workstation, then a
  villager**, to send the villager to work there: a jobless one takes the job, one that already traded moves to a
  new workstation of its own profession with all its offers. Nobody else takes a workstation bound this way.
  **Right-click in the air** and the ledger opens as an album: a guide to the mod, and every profession with a photo
  of the villager, what its shop needs, what a better shop gives and everything it can trade at each level (read
  from the game's trade data, so data packs show up too). The village tab shows the village around you: the bell,
  its owner and working day, the warehouse with today's needs, and every trader nearby, open or closed; click one
  (or right-click the villager with the ledger) for its page: photo, level, shop tier, fatigue, mood, the full shop
  report and its current offers. The blueprints tab has buildings for shops to copy (see Blueprints below).
- **Decoration stays decoration**: a workstation that a working villager's shop counts as decoration (a barrel as
  the librarian's storage, a lectern as the cartographer's map stand) isn't taken by jobless villagers.
- **Shop owners**: whoever places a workstation owns that shop and may send villagers to it without asking anyone.
  In a village with an owned bell, the bell's owner and council manage every shop (`shops.village_owner_overrides_shops`).
- **Shop Sign**: hangs under a block (a ceiling, a chain or a fence, like a lantern), shows OPEN or CLOSED on both
  sides, gives a redstone signal while open, and a comparator reads the shop tier. Hang it under a redstone lamp and
  the lamp lights up while the shop is open.

![Ledger](docs/screenshots/ledger.png)
<!-- screenshot: ledger report in chat with the particle outline -->

### Market board
Right-click it to see every trader around the village: profession, shop tier, open or closed, distance and
direction, and all offers. Enchanted books are listed on their own line. Search for "Mending" and click the
librarian: it glows for 15 seconds.

![Market board](docs/screenshots/board.png)
<!-- screenshot: market board with a search -->

### Village market
What you sell to villagers goes to a warehouse at their village's bell, and the village uses it up day by day: a
trade's worth of each good per three villagers. Sell sticks while the village is short of them and the fletcher asks
a fifth fewer per emerald; keep selling and it asks for more, up to twice as many, until the warehouse is full and it
says the village has enough for five days. Each day the village needs one or two goods, the ones running out first,
and pays better for them. The market board shows today's needs and how long every good lasts. A village without a
bell has no market.

### Crafting
Villagers make what they sell. Buy out a weaponsmith's swords and it says to come back in a few minutes: it will
forge more. It works at its shop in its work hours, 3 minutes in a store, 4 in a shop, 5 at a stall, and then sells
swords again. While it makes them, vanilla's restocks leave the swords alone, so they really are gone for those
minutes; the restocks still refill its other offers. Each offer is made again twice a day at most, then it waits for
a restock as in vanilla, and so does a villager without a shop. Restocks themselves come twice a day, a morning
and an afternoon one half a working day apart (vanilla lets them come every ten minutes;
`crafting.restocks_on_schedule`). Every profession has its own words for it: a librarian writes more books, a
fisherman catches more fish. `crafting.*` sets the times and the limit.

While it works, the villager goes round the stations of its trade with the work in hand. A weaponsmith heats an iron
ingot at the lava (a lava cauldron or a pool), hammers it on the anvil, heats and hammers it again until it holds the
sword, quenches the blade in water for a moment with a hiss of steam and sharpens it at its grindstone. A librarian
takes a book from the shelves and writes at its lectern, a fisherman fishes, cleans the catch and smokes it, a butcher
takes meat from the ice, cuts it on the chains and smokes it, a mason chips cobblestone and cuts it, and so on: every
profession has its round. One round takes as long as the making, each step about as long as it would really take: the
forging most of it, the quench a few seconds. What it does follows what it makes: a diamond sword is cut at the
grindstone and set on the anvil, never heated in the lava; a bell is gold, which isn't quenched; chainmail is forged
from nuggets, a shield from planks and iron, a stone axe chipped from cobblestone; cooked chicken starts as a chicken,
a pumpkin pie as a pumpkin; a librarian puts a lantern or a clock together from what is in its chest instead of writing
it. A player who comes by halfway finds the villager at the anvil. Stations
up to 10 blocks from the workstation are used; one the shop doesn't have, or the villager can't get to, is skipped.
Villagers share stations: when another villager works at the forge, a smith takes another lava cauldron if there is
one, or waits its turn, so two never stand at one anvil.
Villagers walk round their stations, not over them. While a villager works at a station, players can't use it
(`crafting.lock_stations`), and a furnace, smoker, campfire or candles it works at burn meanwhile. The round is
shown only while a player is near (`crafting.animations`). Going round its stations, even the far ones, a villager
is at its shop: its prices and its sign stay as they are.

The stations matter (`crafting.stations_matter`). Without a key one, or one the villager can't get to (lava behind
glass), it doesn't make the thing at all and says why: no forge for an iron sword, no anvil, no water for the
cleric's bottles, no field, no oven for bread, no campfire or smoker for cooked fish. It comes back with a restock.
Without a lesser one the thing comes out worse: a sword not sharpened or not hardened, armor sewn in a hurry, a bow
never tried out lose a quarter of their durability each and say so in red; meat badly cut, arrows of poor wood,
stone or wool in short supply come fewer to the trade. A restock, or the next one made properly, is as good as new.
The ledger's page of a villager, and `/fairtrade inspect`, say what it can't make in its shop and what comes out
worse.

### Special orders
A weaponsmith, armorer, toolsmith, librarian, cartographer, fletcher or mason that becomes a master (level 5) says so
over the hotbar, and its trading screen gets a **Special order** button. It opens a **form** on paper: the master and
what it makes, the price now and on collection (the same discounts and floor as any trade, explained on hover), the
days of work and the terms. Sign at the bottom with the mouse to place the order, or refuse at the top right. It takes
orders in a store with the key stations of its trade; otherwise the button is greyed out and says what is missing.
Players without the mod on their client get the order as the master's last trade instead.

Signed, you pay half and get an **order ticket** with the terms and your signature; right-click it any time to read
the form, with the days left or "Ready, come and collect it!". The master works on the order for 3 days of its work hours at its
shop, going round its stations, with a short break after each round of the work. It trades only on its breaks and
after work, and then only its simplest goods (its first level's); otherwise it says it is busy and to come at a
break. Whoever brings the ticket afterwards and pays the rest (right-click the master with the ticket in hand) signs
"Received" on the form and gets something better than any trade: the master holds it up with enchanting sparkles, the villagers about turn to look,
and a moment later it hands it over. The ticket stays with you, stamped DONE with both signatures. Only then do you
see what it is: a diamond weapon, piece of armor or tool with 3
to 5 enchantments and more durability, a book of enchantments at their highest level, maps to a mansion, a monument
or trial chambers, an enchanted bow or crossbow or a stack of strong tipped arrows, stacks of fine stone. It comes out
good, excellent or, now and then, a masterwork: less often from a master tired or gloomy over the work, and a step
worse for each lesser station it lacked. A master that dies with an order drops the deposit; an order left
uncollected for 10 days is given up. The ledger shows how long it has to go. `orders.*`.

### Blueprints
The ledger book's Blueprints tab holds buildings for shops to copy: who drew each one and which villager it is for,
a plan seen from above that you go through layer by layer (the workstation framed in gold, hover a cell for the
block), and the materials it takes next to how many of each you carry. The mod comes with a workshop for each of the
13 professions, the ones of `/fairtrade demo`: a store (tier 3) with every station of the trade, built in a 11 by 9
plot. Every blueprint of the mod is checked to be a shop of the tier it is made for when built on its own, and each
workshop's villager to find every station of its round for everything its profession sells.

**Show it in the world** and the book closes: a see-through ghost of the building follows your eyes. Right-click puts
it down, left-click turns it, sneak and right-click puts it away. Then build into the ghost: blocks in place
disappear from it, a wrong block in the way gets a red frame, and the book shows how many blocks are built. Build
layer by layer as in Litematica: **Home** switches between all layers, only one layer and every layer up to one
(starting at the lowest one not finished), **Page Up** and **Page Down** move the layer, **K** jumps to the next
layer still to build, and a finished layer gives way to the next by itself. **N** picks an axis (X, Y, Z, none) and
the **arrow keys** move the ghost along it a block at a time (up and right +1, down and left -1). In the top right
corner a plain list shows what the layers shown still need, with how many you carry; the rows come in one by one,
with an enchanting table and a rising experience chime the first time a ghost is put down (**M** slides the list
away and back). Chests, beds and signs show as their shape. Once every block is in place the ghost goes away
(`client.hide_finished_ghost`). The keys can be changed in Controls, and the plan in the book follows the same
layer. The ghost is yours alone until you show it: **J** opens who sees it, only you, everyone, or the players you
pick, so friends build one house together. They see it where you put it, with the layers you show, and it follows
when you move it (they need the mod; `blueprints.share_ghosts`).

In creative mode, **Build it now** in the book puts the whole blueprint where its ghost stands: it goes up block by block,
layer by layer from the ground, with the sound of each block, in about 5 seconds (`blueprints.build_seconds`, 0 for at once).
Under it, **How** switches between block by block and all at once, which is lighter on a slow computer
(`client.animated_build`, each player's own). Blocks
holding something (chests, bells) are left alone. `blueprints.build_now` says who may: anyone in creative (default),
operators in creative, or nobody.

Blueprints come from three places:

- the mod itself;
- data packs: `data/<namespace>/fairtrade/blueprints/<name>.nbt` or `.litematic`;
- the server's own folder `config/fairtrade/blueprints/`. Operators save a building there by right-clicking two
  opposite corners with a stick (a frame shows the area: green fits, red is too big) and typing
  `/fairtrade blueprint save <name>` (the corners are cleared after it; lime concrete on a clicked corner is left
  out, so you can mark corners with it), or with `/fairtrade blueprint save <name> <from> <to>`, or drop in files: a structure block's `.nbt` (from
  `saves/<world>/generated/minecraft/structure/`) or a Litematica schematic `.litematic` (from `schematics/`).
  `/fairtrade reload` picks up new files.

A `.json` of the same name beside the file can add what the blocks don't say (all optional):
`{"name": "Corner library", "author": "Steve", "profession": "minecraft:librarian", "tier": 3}`. Without it, the name
and author come from the .litematic or the file name, and the profession from the workstation in the building.
Blueprints of older game versions are updated as the game loads them, but an older game can't read a newer file:
save blueprints in the oldest version they are for (1.21.1 or 26.2). Blocks of mods that aren't installed are left out, with a
warning in the log.

### Labor contract
Hire a villager (paper + ink sac + feather, plus a signing bonus in emeralds): it follows you like a pet,
teleports after you, never gets into a boat, and the contract ends when it takes a new workstation. The humane way
to move a villager.

### Village laws
Sneak and right-click the bell with an empty hand to set the village's working day: wake up, work hours, bedtime.
The first player to save the laws owns the bell; they can add friends to the **village council** and hand the bell
over. A **Work Schedule** (2 paper + clock) sets the hours of one villager.

Overworked villagers get **tired** (higher prices), then **exhausted** (they mix up their goods), and finally go on
**sick leave**: a day in bed, shorter with a cleric at a shop nearby. Villagers without laws never get tired.
Death from exhaustion exists, but only if you turn it on.

### Village calendar
A bell with laws keeps a calendar (its owner can turn it off on the laws screen). Every third day is a **market
day**: in their working hours the villagers stand round the bell and trade there a little cheaper, the bell sounds in
the morning, and now and then a wandering trader turns up. Every seventh day is a **day off**: the villagers rest and
don't trade. Working into the night (18:00 to 06:00) is a **night shift** and costs a little more. Shop signs say BUY
or OFF, the market board and the ledger tell what day it is. Craft a **wall calendar** (paper, a stick, black dye) to
see the month and mark days for the whole village.

### Leisure
Villagers need to get out in their free time: to the village bell, or 16 blocks away from their shop and bed (a bell
put up inside a trading hall doesn't count: the villager has to leave its workstation and bed behind). One
that doesn't is **bored** after a day (+10%, no short-day discount) and **gloomy** from the third (+25%, restocks
once a day, and under a law rests worse). One walk puts it right. A bed in the shop and a villager that never leaves
it is exactly what this is about. It works with and without laws; babies, nitwits and hired villagers never get
bored, and days a villager spends in unloaded chunks don't count. The ledger tells how many days and where to go.

![Laws screen](docs/screenshots/laws.png)
<!-- screenshot: the laws screen at a bell -->

### The villagers' union
A village remembers what players do to its villagers: trading with ones kept in a cell or a boat, hitting or killing
them, working them into sick leave with a schedule, locking up its children, wrecking their homes (breaking the bed
or the workstation a villager claimed; the rally then demands it gets one again). Each player answers for their own: a
rally about prisoners is about the ones that player traded with. Enough of it and the player is warned, and
the next working day the villagers **rally**: at the bell, or round the prisoner's cell, with placards up, the
children running round them with little flags, and nobody in the village trades with anyone. The placards show what
it is about: a villager behind bars, children in a cage, a clock with too many hours, a gravestone, a slogan, now and
then the culprit's own face, crossed out (the placard model is by martyr_1).

- **The petition.** Before a rally a villager hands you a sheet with the demands and a deadline. Sign it with the
  mouse and you have two days to put things right; refuse, and the rally goes ahead. A promise broken brings the
  rally at once, and angrier.
- **Ending it.** Put things right (the villagers like you better for it), or pay the union off at the bell (right-click
  it with 16 emeralds). A rally that lasts the working day is ignored; three ignored rallies and the village boycotts
  you for three days.
- **Escalation.** At a picket against a player who ignored a rally before, the picketers break an opening in the
  cell (one soft block, or both blocks of a soft wall two blocks high: wood, glass, a fence, a door, a trapdoor; never
  stone) or the boat, and walk the prisoner to the bell (only with `mobGriefing` on). During a boycott, or after two
  ignored rallies, the village's iron golem walks up to you once a day and hits you once, never below four hearts
  (not in creative, not on peaceful).
- **Thanks.** When all is well in a village, now and then the villagers gather at the bell to thank the player who
  trades with them most: one of them makes a short speech and hands over a wrapped gift with emeralds, a flower and
  something by luck.
- **The union tablet.** A cartographer of level 2 sells it (8 emeralds). Right-click it and a chalk board slides up
  and is drawn on: "My affairs" charts the last week of what the village at the nearest bell held against you, with
  the grumbling and rally levels in red, the causes (cells, boats, overwork, killings, children) as hatched bars, and
  the petition, ignored rallies and a boycott; "Villagers" draws each villager's head with its job, how tired it is,
  bars if it is locked up or in a boat, a red cross if it is on sick leave. In survival in words, in creative in
  numbers. "More" grows the board and draws two weeks of the village's attitude to you: each thing that happened a
  point on the line, red where it got worse and green where better, a bubble saying what it was when you point at it,
  and the journal by day under it.

- **Speech bubbles and chants.** What villagers say shows in a bubble over their heads for about three seconds, like a
  name tag: refusals, a master's news, "sold out, I'll make more", the price explained. Frequent lines have a few ways
  of saying them. A rally chants its demands in big red shaking bubbles, now and then in chorus, with the villagers'
  cries: "Free the librarian!", "Give the farmer the bed back!" (`rallies.chant_seconds`, 6). Bubbles, chat or both:
  `client.speech`. Players without the mod get the lines in chat or over the hotbar.

Everything is in `rallies.*`, and `rallies.enabled: false` turns it off; the presets set how strict the union is. `/fairtrade rally demo` builds a rally to
look at next to you; `/fairtrade rally debug` says why the picketers don't break a cell open or the golem doesn't
come, or what they are doing.

### Advancements
A "Villager Union" tab of 25, with the mod's items as icons: Open for Business, A Roof Over the Counter and Honest
Business (a stall, a shop, a store), Hired Hand, Made to Order and Masterpiece, They Have Placards and how a rally ends
(Fair Enough, Hush Money, Jailbreak), Word of Honor, Hooray for You! and Village Favorite (thanked three times), Know
Your Rights and The Fine Print (the tablet), Rule of Law and Council Meeting, By the Blueprint, Seven Quiet Days, Union
Approves, Where's My Librarian?, and four hidden ones for the less proud moments.

## Try it
`/fairtrade demo` (operators) builds a street of workshops around you: a store for each of the 13 professions with every
station of its trade, its villager always at work going round them, a bed in each. In the middle of the street the bell,
and on a little plaza the market board, a chest with every item of the mod, a villager locked in a cell and one in a
boat. It takes 81 by 27 blocks and refuses to build over existing blocks unless you add `force`.

## Commands
| Command | Who | What |
|---|---|---|
| `/fairtrade inspect [target]` | everyone (configurable) | shop report of the villager or workstation you look at |
| `/fairtrade config` | everyone | open the settings screen (needs the mod on your client) |
| `/fairtrade reload` | operators | reload `config/fairtrade.json` |
| `/fairtrade demo [force]` | operators | build the demo street of workshops |
| `/fairtrade laws release\|clear <pos>` | operators | free a bell whose owner is gone / remove its laws |
| `/fairtrade rally [<bell>] start\|petition\|thanks <player>` | operators | start a rally against a player, plan one with its petition, or gather the villagers to thank them |
| `/fairtrade rally [<bell>] stop\|forgive <player>` | operators | call a rally or a thanks off / forget what the village holds against a player |
| `/fairtrade rally [<bell>] debug` | operators | why the breakout or the golem's warning doesn't happen, or what they do now |
| `/fairtrade rally demo [force]` | operators | build a rally to look at next to you |
| `/fairtrade blueprint save <name> [<from> <to>]` | operators | save a building as a blueprint for the ledger book (without coordinates: the corners picked with a stick) |
| `/fairtrade blueprint clear` | operators | drop the corners picked with a stick |
| `/fairtrade debug perf [seconds]` | operators | how much of the server tick the mod takes |
| `/fairtrade debug village [radius]` | operators | shop tiers of the villagers around you |

## Configuration
`config/fairtrade.json`, created on first start. Every setting is also on a settings screen: `/fairtrade config`, or
with **Mod Menu** installed, Mod Menu → Villager Union → Configure. Price changes are shown there in percent (+25%, -10%), with Gentle, Standard
and Strict presets (the price changes, the price floor and how strict the union is) and a Reset all button. Highlights:

- `pricing.multipliers.*`, `pricing.tier_bonus.*`: the price changes above; `combine_mode`: worst penalty or multiplied.
- `features.*`: turn the badge, sign, ledger, board, contract or stay-at-shop behavior off.
- `messages.*`: the trade messages over the hotbar, tips in chat, sick leave news. `client.show_status_badge`:
  hide the trading badge just for you, on any server; `client.show_stock`: the number under each offer's arrow in
  the trading screen, how many more times it can be traded before it sells out.
- `pricing.min_multiplier`, `pricing.max_multiplier`: bounds of the final price change, all causes together.
  `pricing.price_floor`, `pricing.price_floor_mistreated`: the lowest share of the base price any discount leaves.
- `laws.fatigue_enabled`: laws without fatigue (they only set the hours).
- `laws.enabled`: village laws and fatigue on or off. `laws.death_enabled`: off by default.
- `laws.protect_owned_bells`, `laws.explosion_proof_owned_bells`: who and what may destroy an owned bell.
- `laws.schedule_without_owner`: who may set a villager's schedule when its village has no owned bell.
- `laws.auto_release_days`: an owner away this long loses the bell to their council (0 = never).
- `leisure.*`: villagers getting bored without going out, how far counts as going out, the prices, restocks and rest
  of a gloomy villager. `leisure.enabled: false` turns it off.
- `market.*`: the village warehouse: how many days of stock are short, plenty and full, the prices for each, the
  daily needs and how fast villagers use goods. `market.enabled: false` turns it off.
- `crafting.*`: villagers making what sells out: the minutes it takes, the stations, the rounds. `orders.*`: special
  orders from masters: the days of work, the price, the breaks, how long a finished one waits.
- `rallies.*`: the villagers' union: points for each offence and the threshold of a rally, the payoff, the boycott,
  the petition, the thanks, the breakout (`jailbreak`), the iron golem's warning (`golem_warning`) and the union
  tablet (`tablet`, `tablet_price`).
- `blueprints.enabled`, `blueprints.max_size`: the Blueprints tab of the ledger book, and the largest blueprint loaded
  (48 blocks each way by default).
- `shops.*`: keep villagers off decoration, sending villagers with the ledger, how far, which fence gates villagers
  open, and whether the bell's owner manages other players' shops.
- `register_content: false`: no blocks or items, so players **without** the mod can join; prices, messages and
  `/fairtrade inspect` still work.

Shop rules: `data/<namespace>/fairtrade/shop_rules/<profession>.json`, with `_default.json` for professions
without their own rule (modded ones included).

## Compatibility
- **Fabric:** Fabric Loader 0.19.5+ and Fabric API 0.161.0+ (0.116.0+ for 1.21.1). Optional: Mod Menu (settings screen).
- **NeoForge:** 26.2.0.57+ for 26.2, 26.3.0.26-beta+ for 26.3 (still a beta NeoForge), 21.1+ for 1.21.1. The settings
  screen opens from the mod list's Config button.
- **Optional on both:** Jade (villager state, shop tier, price and fatigue when you look at a
  villager). WTHIT isn't available for 26.3 yet.
- **Server:** the mod must be on the server. Players without it can join when `register_content` is off (no
  blocks or items); with it on, everyone needs the mod. The trading badge, board, laws screen and settings screen
  need the mod on the client.
- **Iron farms and breeding** are untouched as long as you don't set laws there. A law without sleep stops golems
  spawning from gossip (villagers must have slept within a day); a law without free time slows breeding.
- Modded professions use the `_default` shop rule and follow laws like everyone else. Wandering traders are left
  alone unless `affect_wandering_trader` is on.

## How it was made
The code was written with an AI assistant (Claude) following vvvlg12's design: the features, the decisions and the
testing in game are theirs. The icon is vvvlg12's; the ledger texture started as the assistant's draft and was
finished by vvvlg12 in Aseprite. The market board, shop sign and placard models are by martyr_1, with thanks. The houses of the rich villages are built by `_gerostray_`. The
other textures are the assistant's placeholders.

## License
MIT, see [LICENSE](LICENSE).
