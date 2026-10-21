---
name: release
description: Prepare a Villager Union release - version number, changelog, upload notes, full verification, jars, then (with the owner's OK) push, merge to main and tag. Use for "/release", "выпускаем", "делаем релиз 0.x.y". The owner uploads to CurseForge and Modrinth; never do it for them.
---

# Release

Follow CLAUDE.md. Talk to the owner in Russian, simply.

## 1. Version

- Ask which number if it isn't clear: a fix is the last digit (0.3.1 -> 0.3.2), new mechanics the middle one.
- If the version was built but not uploaded yet, new fixes can go into it instead (ask the owner whether it is on
  CurseForge already).
- The number lives in `gradle.properties` (`mod_version`), `docs/curseforge.md` and `docs/modrinth.md` (jar names,
  display name example, changelog line): `git grep -n "<old version>" -- . ':!CHANGELOG.md'`.

## 2. Changelog

`CHANGELOG.md`, newest section on top, as the ones below it: `## <version>: <short title>`, the line about Minecraft
versions and loaders and whether old worlds load, then `### New` / `### Changed` / `### Fixed` with a bold lead per
item. Written for players: what they notice, not class names. No long dashes. Credit players who found bugs by their
nick (`Thanks to <nick> for ...`). A changed save format needs a migration and a line saying old worlds load.

## 3. Verify

Run the `verify` skill in full. Everything must pass (assemble may fail only on 1.21.1 tasks). Then copy the four
jars into `C:\Users\vvvlg\Documents\fairtrade\Готовый мод\<version>\`, replacing what's there.

## 4. Commit

One commit `Release <version>: <what's in it>` with the version bump, changelog and docs. Never commit
`Экспорт вещи` or `docs/context.md`. Trailer: `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## 5. Push (only with the owner's OK)

Ask first, in one message, what will happen. Then, in the main checkout `C:\Users\vvvlg\Documents\fairtrade` (it has
the version branch, e.g. `0.3.0`, checked out):

```bash
git merge --ff-only <work branch>      # the version branch catches up with the work
git fetch . <version branch>:main      # main = released
git tag v<version>
git push origin <version branch> main v<version>
```

Moving a tag that is already on GitHub needs `git push -f origin v<version>`: auto mode may block it, then give the
owner the two commands to run themselves.

## 6. Upload texts

Give the owner, ready to paste:
- the changelog for the site: the new section as plain text with `- ` items (the CurseForge editor is WYSIWYG);
- for each of the four files, the display name `Villager Union <version> (<Loader> <mc>)`.
Remind them: release type Release, Fabric files need Fabric API as a Required dependency, check the full file name
by hovering it (the field cuts it), the blue "values copied from" note only means the form took the last file's
settings. Then check their screenshots of the forms if they send them.
