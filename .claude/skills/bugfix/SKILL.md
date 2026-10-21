---
name: bugfix
description: Fix a bug in Villager Union reported by a player or the owner (a screenshot, a comment, a Discord message) - find the cause, fix it, cover it with a test, verify, note it in the changelog with credit. Use for "/bugfix", "баг", "игрок пишет", "друг нашёл", or a screenshot showing something wrong.
---

# Bugfix

Follow CLAUDE.md. Say the effort level (High for code). Talk to the owner in Russian, simply.

## 1. Understand

- Read what the player actually reports; screenshots often show more (the journal's numbers, the block layout).
  If the report is unclear, ask the owner one short question rather than guess.
- Note who found it (nick) for the changelog.

## 2. Find the cause

- `ARCHITECTURE.md` says where each system lives. Check the code, not memory.
- Shop checks: rules are datapack JSON. `src/main/resources/data/fairtrade/fairtrade/shop_rules/_default.json` is
  for modded professions; each vanilla profession has its OWN full copy in
  `src/main/resources/data/minecraft/fairtrade/shop_rules/<profession>.json` (13 files). A rule fix usually has to go
  into all of them: `grep` first.
- Minecraft names differ between 26.2 and 26.3: check the decompiled sources (`.gradle/loom-cache/minecraftMaven/
  net/minecraft/minecraft-clientOnly-*/<mc>/*-sources.jar`).

## 3. Bug or rule change?

- A bug (the game does what nobody meant): fix it.
- A change of rules or balance (what a shop needs, prices, how a mechanic works), or anything a player could see as
  a new mechanic: tell the owner the options in a few lines, recommend one, and wait for their choice.
- Look for the same bug elsewhere (other professions, the other loader, the other version) and say what you found.
  If the fix shifts balance somewhere else, keep the balance and tell the owner how.

## 4. Fix

- Numbers and thresholds go to the config (`FairTradeConfig`, with labels in lang `en_us` and `ru_ru`) or datapack,
  not code. Player texts in both lang files, no long dashes; Cyrillic edited with the Edit tool.
- Don't break saves: changed state data needs a `format` bump and a migration.
- Packets from the client are checked on the server. Single player, server and co-op must all work.

## 5. Test

- Add a check to the closest game test in `src/gametest/java/com/vvvlg/fairtrade/gametest/` (it fails without the
  fix, passes with it) or a unit test in `src/test` when no world is needed.
- Run the `verify` skill: `quick <Test>` while working, the full run before handing over.

## 6. Hand over

- Commit: a small commit per fix, message in English saying what players notice; trailer
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- `CHANGELOG.md`: an item under `### Fixed` of the coming version, credit the finder.
- Jars for the owner to try: copy them to a clearly named folder in `C:\Users\vvvlg\Documents\fairtrade\Готовый мод\`
  (e.g. `проверка <что>`) so they don't mix with released ones; remove it after the release.
- Tell the owner what changed and what exactly to check in game, step by step.
