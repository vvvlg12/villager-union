---
name: verify
description: Full check of Bellringer before a release or after a fix - data check against every game version, Fabric unit and client game tests, NeoForge smoke on 26.2, 26.3 and 1.21.1, 1.21.1 unit tests, then all jars. Use for "/verify", "проверь всё", "прогони тесты", or before /release. "/verify quick TestA,TestB" runs only those game tests; "/verify neo" only the NeoForge smoke and jars; "/verify data" only the data check.
---

# Verify

Tell the owner (in Russian) what runs and roughly when it ends, in German time: full ~50 min, quick ~1-2 min per
test (a part of a big test under a minute), neo ~8 min, data ~2 min. Ask them not to click into the test game windows that pop up.

## Run

The script runs detached: a background Bash is cut after 10 minutes, and a visible console freezes when clicked.
From PowerShell, with `<root>` the checkout or worktree you work in, and the args after the script (`quick A,B`,
`neo`, or nothing for the full run):

Quick runs on Fabric 26.3 only; add `both` as the last word (`quick A,B both`) to run 26.2 too, once before a commit.
A big test can run only some of its parts: `quick LawsTest:bellScreen+workAtNight,RallyTest` (parts are named in the
test's `runTest` with `Arena.runs("name")`; a part may need the ones before it, then name them too).

```powershell
Start-Process -WindowStyle Hidden -FilePath "C:\Program Files\Git\bin\bash.exe" -ArgumentList "<root>/.claude/skills/verify/verify.sh"
```

Watch `<root>/build/verify/verify.log` with Monitor (one line per step, `DONE` at the end), timeout at the maximum,
re-armed on expiry with `tail -n +<seen+1>` so old lines don't repeat:

```bash
tail -n +1 -F <root>/build/verify/verify.log 2>/dev/null | grep --line-buffered -E "exit|DONE"
```

Each step also has its own log, `build/verify/<step>.log`.

## Read the result

- `data exit 0`: every block, tag and property the shop rules, the mod's tags, the blueprints and the structure
  templates (rich village houses) name exists in each
  game version (tools/CheckData.java, `:<project>:checkData`). Not 0: `data.log` lists each problem as
  "version  file: what". A 1.21.1 one is usually fixed by a rule in versions/1.21.1/port.resources.replace or a
  1.21.1 copy of the file (blueprints: tools/DowngradeBlueprint.java).
- `fabric-1.21.1 exit 0`: its unit tests passed. 1.21.1 has no Fabric game tests; its NeoForge smoke (`neo-1.21.1-*`, the
  same smoke test through the port rules) runs a real server and client. The rest: check it in game by hand.
- `fabric-<mc> exit 0`: unit and game tests passed. Not 0: grep its log for `FAILED`, `AssertionError`, `[fairtrade]`.
- `neo-<mc>-*`: the script reads the log itself, `exit smoke-failed` means a check failed: grep the log for
  `SMOKE not ok`, `SMOKE FAILED`, `step failed`. The setup phase starts from a new world each time.
- `assemble exit 0`: all six jars built.
- `prism exit 0`: the owner's four Prism instances ("Bellringer <mc> <Loader>") got the new jars (`prism.sh`). After a
  run with a failure that you then cleared with `quick`, run `bash .claude/skills/verify/prism.sh` yourself.
- Jars land in `<root>/Готовый мод/<mod_version>/` (six: fabric and neoforge, 26.2, 26.3 and 1.21.1, named
  `villager-union-<loader>-<mod>-mc<minecraft>.jar`). In a worktree that is
  the worktree's own folder: copy them to `C:\Users\vvvlg\Documents\fairtrade\Готовый мод\<mod_version>\`, the one
  the owner looks at. Never leave old jars there under the same name.

Report to the owner briefly: what passed, what failed and why, where the jars are.

## Notes

- A test that fails once with a timeout can be flaky (the game window lost focus): rerun just it with `quick`.
- After any `fabric.mod.json` edit a client game test is a must (the 0.2.0 entrypoints broke from a text replace).
- After data, advancement or recipe changes the NeoForge smoke is a must (`neo` at least).
