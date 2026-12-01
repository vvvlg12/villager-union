# What comes next (agreed with the owner, updated 2026-10-31)

State: 0.4.0 is released (tag `v0.4.0`, six jars on CurseForge). The project is now called **Bellringer** on the
sites (old name Villager Union); inside the mod the name still says Villager Union until 0.4.1. Mod id `fairtrade`,
the `/fairtrade` commands and saves do not change. Target: 1.0.0 at the end of December 2026. Every new mechanic still
needs a short plan and the owner's OK before code (see `AGENTS.md`).

Order of versions: 0.4.1 (small), 0.5.0 "Village trust" (big, the reputation update), 0.6.0 "Year of the village"
(festivals, the fair), then polish, a new trailer and screenshots, 1.0.0. If a version gets too big, the fair and the
festivals move to 1.1.0; the mod must be stable at 1.0.0 more than it must be full.

## 0.4.1 (small, in this order)
1. **Rename inside the mod** to Bellringer: `fabric.mod.json`, `neoforge.mods.toml`, lang files (advancement tab,
   screens, creative tab), docs, jar names (`bellringer-...`). Put the owner's new icon `docs/icon-bellringer.png`
   (512x512, his own pixel art) in as the mod icon `assets/fairtrade/icon.png`: it has no Mojang textures. Run a client
   game test after the metadata edit.
2. **A vanilla village house is a stall, not a shop.** Today it gives shop experience (x1.25) with no discount; the
   owner wants it to read as a stall, so building a real shop is worth the effort. Rich-village houses keep their tier.
   Say so in the changelog (villagers of ordinary villages level a little slower). A first version is on the branch
   `codex-0.4.1` (written by Codex, not reviewed yet).
3. **Creative tab icons for showcases:** the 13 showcase stacks all show the same icon (the BLOCK_STATE component is
   not used by the item model); each should look like its trade.
4. **Showcase shows its keeper:** right-click a showcase: the keeper glows (`market_board.glow_seconds`) and a hotbar
   line shows name, tier, open or closed. A first version is on branch `0.4.1-wip` (`Showcases.introduce`).
5. **Tips:** shift + right-click with an emerald on a villager. Each emerald adds +0.5 attitude (one union grievance
   point per 2 emeralds), at most 4 emeralds a day per villager. With a 35% chance, once a day, the villager gives a
   small discount (about 4%) the next day. No vanilla gossip. Config under `tips.*`. Math is started in
   `core/TipMath.java` on `0.4.1-wip`. Tips are per villager: they are the first step of the villager affinity in 0.5.0.
6. **Village demand:** buying a lot of one item raises its price at all traders of the village (8 free a day, then +2%
   each, at most +20%, cools in 3 days, per village, the price floor stays).
7. **Speech mode setting `speech_style`:** NORMAL (villagers say lines) and IMMERSIVE (default): sounds, particles and
   neutral hotbar lines instead of villager speech; the rally chants become rhythmic sounds; chat announcements about
   the village stay. Reason: in Minecraft villagers do not speak any language. Icons in bubbles later.
8. **Shop sign pictograms** instead of the words OPEN, CLOSE, BUY, OFF: green emerald (open), crossed emerald
   (closed), emerald with an arrow or basket (market), blue moon with "zzz" (day off). Placeholders first, the owner
   and martyr_1 redraw them. Check other textures (calendar, board, tickets) for text.
9. **Fix:** the Fabric `minecraft` dependency of the 1.21.1 jar is `~1.21.1`, which also lets it load on 1.21.2 to
   1.21.11 where it crashes; make it exactly `1.21.1`. Check the 26.2 and 26.3 ranges too.

## 0.5.0 "Village trust" (the reputation update, big)
Why: today bad behaviour is punished richly (grievances, rally, boycott, golem), but good behaviour only brings the
thanks gift (24 trades, 20% chance, once a week), and nothing outside the `union` package reads reputation: prices,
orders and the market ignore it. Also the state lives on the village bell, per player and per village, and does not
spread: a player can run into a village, take it over, set camp-like conditions and run away. The owner wants trust to
be earned, to matter, to be personal for every player and to travel faster than the player.

Build it in steps, check in game after each one (agreed order, details need a short plan and the owner's OK):
1. **Villager affinity (decided: per villager, per player).** Each villager has its own attitude to each player,
   stored on the villager (a small attachment with a `format` and a migration), growing from trades with that
   villager, tips, special orders and village orders. It grows only while the villager is at work in decent
   conditions, never for one in a 1x1 cell or a boat. Capped. A dead villager takes its friendship with it. A player
   can raise one seller and buy from it with a discount; the discount has a cap and the price floor stays.
2. **Village trust.** The village's trust in a player = the sum of its villagers' affinity plus the player's deeds
   (grievances lower it). Five or six steps (stranger, acquaintance, regular, one of us, keeper of the bell), thresholds
   in config, it cools slowly so "run in, act, run away" does not work. Today's trade count ("patron") is the
   starting point.
3. **Effects, all personal for every player:**
   - a small personal discount from affinity;
   - greetings (in the IMMERSIVE style: sounds, particles, bows at the bell for a trusted player; a cold shoulder for
     a distrusted one, shops closing a bit earlier);
   - **the keeper of the bell:** only a player on the top step may change the laws of the village (several keepers
     are allowed; the title is lost by abuse; a clear hint "trust N of M" for the others). Idea from the owner's
     friends;
   - protection (the golem is called, the bell rings during a raid);
   - the best-offer tip (a hint like "a master with Mending is next door", or first access to rare offers; works with
     the market board);
   - cheaper or faster special orders; repair at masters (below) opens from a step.
4. **Village orders:** the village asks for goods at the bell warehouse (the village market already stores them), the
   reward is emeralds and trust.
5. **Tablet page "Villages"** (no separate passport item, the owner decided): villages visited, the step with a stamp,
   what is needed for the next step, what is open, a list of friend villagers. Drawn in chalk like the rest.
6. **Rumours between villages:** reputation spreads to the nearest villages, bad news fast and weak, good news slow
   and weak. The hardest part (find the neighbouring villages and link their bells), so last, possibly 0.5.x.

**Moved to 0.5.1 (owner, 2026-12-01):** the effects of step 3 beyond the discount (greetings, protection, the
best-offer tip, cheaper special orders), village orders (step 4), and the repair and showcase items below.

Also in 0.5.0 at first:
- **Repair at masters** (armorer, toolsmith, weaponsmith) from level 4 only, by ticket like special orders, at most 6
  working hours, netherite refused ("I have no idea what this material is"), enchantments kept, price by wear. May
  be tied to a trust step.
- Redo the cartographer's showcase look (it reads as a cartography table). Showcase models by martyr_1 go in if they
  arrive; otherwise the placeholders stay.
- Proposed, not yet agreed: a name on a shop sign shown over the shop and on the board; an apprentice effect (a
  level 1 villager next to a master levels faster).

Risks to remember: a save migration (affinity on villagers, old bell data stays valid); many numbers to tune in game;
multiplayer (every player has their own steps, several keepers must not conflict); prices are on the villager and
shared in vanilla, so personal prices must be computed when a player opens the trade (check `PriceApplier` before the
plan); the 1.21.1 port rules.

## 0.6.0 "Year of the village" (festivals, the fair)
- **Frame:** a festival is described by a datapack file (name, dates, discount, rally slogans, decor, hat for the
  villagers). New festivals need no code, so friends and sub-mods can add them.
- **Dates:** the default is the village's own year in game days (the village calendar already exists), not the real
  date: New Year in a green summer world looks wrong. A winter festival belongs to snowy villages (other biomes get
  a lantern or harvest festival). The real date (Halloween on Halloween) is an option, off by default. If a season
  mod is installed, it may be read as an optional compatibility, like Jade.
- **Content:** discounts, themed slogans, decor at shop doors (temporary, removed after, switch in config), hats on
  villagers (pumpkin, cap, wreath) through a render layer on every version, placeholders drawn by the assistant,
  redrawn later by the owner or martyr_1. Clothes for the whole body are not planned (too heavy), maybe 1.1.0.
- About four festivals at most: Halloween, New Year (snowy villages), a spring fair, a harvest festival.
- **The fair ("Yarmarka"):** the last day of the month (always a market day); 2 to 4 wandering traders, bell and
  fireworks, one rare one-use offer per master from a datapack file per profession, gone by evening. It is the first
  festival of the frame. Riskiest: if it is not solid by December it goes to 1.1.0.
- No real snow, falling leaves or weather by season: that is the job of the existing season mods.

## 1.0.0 (end of December 2026)
Stable, no big changes after it. Check: old saves 0.3.x and 0.4.x open; all six builds; hours of play by hand,
especially 1.21.1; fixes from player reports; English and Russian texts match. At the very end: a new trailer
(re-upload) and new screenshots, an updated icon and description on the sites.

## Sub-mods (after 1.0.0, one at a time)
- Without code (datapack or resource pack): a pack for another mod (Create, Farmer's Delight, Hbm), seasonal packs,
  more rich-village houses, translations. Try one such pack first: it shows what the datapack still lacks.
- With code: needs a public API (new conditions, professions); check what can be opened cheaply. Not before 1.0.0.
- Each is a separate site project with its own AI disclosure.

## Ideas, not scheduled
- A passport item: dropped, the tablet page "Villages" does its job.
- Models by martyr_1 (14 showcases, 3D ledger, retextures) when they arrive; clothes on villagers.
- Two things seen in a player's 1.21.1 screenshots, only if reproduced: a sign showing CLOSE with the villager inside,
  and two villagers overlapping at one counter.

## Facts worth knowing
- The owner's own Minecraft server may run on port 25565: tests use their own ports (dedicated test 25591, NeoForge
  smoke 25593).
- Never run two `verify.sh` at once.
- The Modrinth project is under review (AI disclosure set). The owner uploads to the sites himself; never do it for him.
