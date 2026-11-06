# AGENTS.md: Villager Union / Bellringer (mod id `fairtrade`)

Instructions for AI coding assistants (Codex and others). The owner is not a programmer: he designs, tests in game
and decides. Talk to him in Russian, in plain words, saying what changed and why. Code, comments and commit messages
are in English.

**Read first, before any change:** `CLAUDE.md` (project rules, commands, versions, git rules; it is written in Russian)
and the section of `ARCHITECTURE.md` for the part you touch. What went into each version: `CHANGELOG.md`.

## What it is
A Minecraft mod: fair villager trading by where and how a villager works (shops, tiers, laws, calendar, union rallies).
Minecraft 26.2, 26.3 and 1.21.1, on Fabric and NeoForge. Shared code is in `src/`, per-version overrides in
`versions/<mc>/`. Version 1.21.1 is built from the shared code with regex port rules (`versions/1.21.1/port.*`), so a
rename or a move in shared code can break that port without any Fabric test noticing: build all six projects.

## Hard rules
- **Do not push, merge into `main`, tag or publish anything** without the owner's explicit OK. Do not upload to
  CurseForge or Modrinth, ever.
- Never commit the file `Экспорт вещи` or `docs/context.md`.
- Before a new mechanic or a redesign: give a short plan and wait for the owner's OK.
- All numbers and thresholds go to the config (`FairTradeConfig`, with labels in lang `en_us` and `ru_ru`) or to a
  datapack, not into code.
- Packets from client to server must be validated on the server. Singleplayer, dedicated server and co-op must work.
- Do not break saves: states have a `format` field; changing data needs a migration.
- Player-facing text: no long dashes. Edit Cyrillic files with the edit tool, not with shell tools. There is no
  python on the machine.
- Do not change dependency versions unless asked. Do not add Mojang textures or third-party assets. Do not hide AI
  participation: name the model in the commit trailer (`Co-Authored-By: <model> <noreply@...>`).
- Small, logical commits; commit before a big task so there is a rollback point.

## How to check your work
Use the project script, not ad hoc commands: `.claude/skills/verify/verify.sh` (full run about 50 minutes; `quick
TestA,TestB` runs only those client game tests on 26.3 (`both` adds 26.2; `LawsTest:part+part` only those parts); `neo` the NeoForge smoke; `data` the data check). Run it detached
(a visible console freezes when clicked into) and never two runs at once. Compile one version fast with
`./gradlew :fabric-26.3:compileJava` (JDK 25, see `CLAUDE.md`). After any change to `fabric.mod.json` run a client game
test. After data, advancement or recipe changes run the NeoForge smoke.

## Good tasks to give an assistant
Small, testable changes with a clear plan. Be careful with: the speech system, the union, the trade price pipeline and
anything that touches the 1.21.1 port rules.
