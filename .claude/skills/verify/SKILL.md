---
name: verify
description: Full check of Villager Union before a release or after a fix - Fabric unit and client game tests, NeoForge smoke on 26.2 and 26.3, then all jars. Use for "/verify", "проверь всё", "прогони тесты", or before /release. "/verify quick TestA,TestB" runs only those game tests; "/verify neo" only the NeoForge smoke and jars.
---

# Verify

Tell the owner (in Russian) what runs and roughly when it ends, in German time: full ~45 min, quick ~10 min per
test set, neo ~5 min. Ask them not to click into the test game windows that pop up.

## Run

The script runs detached: a background Bash is cut after 10 minutes, and a visible console freezes when clicked.
From PowerShell, with `<root>` the checkout or worktree you work in, and the args after the script (`quick A,B`,
`neo`, or nothing for the full run):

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

- `fabric-<mc> exit 0`: unit and game tests passed. Not 0: grep its log for `FAILED`, `AssertionError`, `[fairtrade]`.
- `neo-<mc>-*`: the script reads the log itself, `exit smoke-failed` means a check failed: grep the log for
  `SMOKE not ok`, `SMOKE FAILED`, `step failed`. The setup phase starts from a new world each time.
- `assemble exit 1` is expected while the 1.21.1 port doesn't compile. It is fine only if every failed task in
  `assemble.log` (`grep "FAILED"`) is a `1.21.1` one.
- Jars land in `<root>/Готовый мод/<mod_version>/` (four: fabric and neoforge, 26.2 and 26.3). In a worktree that is
  the worktree's own folder: copy them to `C:\Users\vvvlg\Documents\fairtrade\Готовый мод\<mod_version>\`, the one
  the owner looks at. Never leave old jars there under the same name.

Report to the owner briefly: what passed, what failed and why, where the jars are.

## Notes

- A test that fails once with a timeout can be flaky (the game window lost focus): rerun just it with `quick`.
- After any `fabric.mod.json` edit a client game test is a must (the 0.2.0 entrypoints broke from a text replace).
- After data, advancement or recipe changes the NeoForge smoke is a must (`neo` at least).
