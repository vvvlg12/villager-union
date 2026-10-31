# What comes next (agreed with the owner, 2026-10-31)

State: 0.4.0 is released (tag `v0.4.0`, six jars on CurseForge). The project is now called **Bellringer** on the
sites (old name Villager Union); inside the mod the name still says Villager Union until 0.4.1. Mod id `fairtrade`,
the `/fairtrade` commands and saves do not change. Target: 1.0.0 at the end of December 2026. Every new mechanic still
needs a short plan and the owner's OK before code (see `AGENTS.md`).

## 0.4.1 (small, in this order)
1. **Rename inside the mod** to Bellringer: `fabric.mod.json`, `neoforge.mods.toml`, lang files (advancement tab,
   screens, creative tab), docs, jar names (`bellringer-...`). Put the owner's new icon `docs/icon-bellringer.png`
   (512x512, his own pixel art) in as the mod icon `assets/fairtrade/icon.png`: it has no Mojang textures. Run a client
   game test after the metadata edit.
2. **A vanilla village house is a stall, not a shop.** Today it gives shop experience (x1.25) with no discount; the
   owner wants it to read as a stall, so building a real shop is worth the effort. Rich-village houses keep their tier.
   Say so in the changelog (villagers of ordinary villages level a little slower).
3. **Creative tab icons for showcases:** the 13 showcase stacks all show the same icon (the BLOCK_STATE component is
   not used by the item model); each should look like its trade.
4. **Showcase shows its keeper:** right-click a showcase: the keeper glows (`market_board.glow_seconds`) and a hotbar
   line shows name, tier, open or closed. A first version is on branch `0.4.1-wip` (`Showcases.introduce`).
5. **Tips:** shift + right-click with an emerald on a villager. Each emerald adds +0.5 attitude (one union grievance
   point per 2 emeralds), at most 4 emeralds a day per villager. With a 35% chance, once a day, the villager gives a
   small discount (about 4%) the next day. No vanilla gossip. Config under `tips.*`. Math is started in
   `core/TipMath.java` on `0.4.1-wip`.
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

## 0.5.0
- **Repair at masters** (armorer, toolsmith, weaponsmith) from level 4 only, by ticket like special orders, at most 6
  working hours, netherite refused ("I have no idea what this material is"), enchantments kept, price by wear.
- **The fair ("Yarmarka"):** the last day of the month (always a market day); 2 to 4 wandering traders, bell and
  fireworks, one rare one-use offer per master from a datapack file per profession, gone by evening. Riskiest, last.
- Redo the cartographer's showcase look (it reads as a cartography table).

## Ideas, not scheduled
- Seasonal events by real date (Halloween Oct 25 to Nov 1, New Year): decor at shop doors, themed rally slogans (the
  cheapest and best first), pumpkin heads on market villagers, candy for tips, a themed fair. Config switch (by date,
  always on, off) and an operator command to force it.
- Models by martyr_1 (14 showcases, 3D ledger, retextures) when they arrive; a Hbm sub-addon after 0.4.0.
- Two things seen in a player's 1.21.1 screenshots, only if reproduced: a sign showing CLOSE with the villager inside,
  and two villagers overlapping at one counter.

## Facts worth knowing
- The owner's own Minecraft server may run on port 25565: tests use their own ports (dedicated test 25591, NeoForge
  smoke 25593).
- Never run two `verify.sh` at once.
- The Modrinth project is under review (AI disclosure set). The owner uploads to the sites himself; never do it for him.
