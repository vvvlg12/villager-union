#!/bin/bash
# Puts the built jars of gradle.properties' mod_version into the owner's Prism Launcher test instances
# ("Bellringer <minecraft> <Loader>"), replacing the mod's older jar there. Run by verify.sh after a build whose every
# step passed; run by hand after any other build the owner is to test. An instance left running keeps its old jar
# locked: close the game and run this again.
cd "$(dirname "$0")/../../.." || exit 1
INSTANCES="$APPDATA/PrismLauncher/instances"
version=$(sed -n 's/^mod_version=\([^[:space:]]*\).*/\1/p' gradle.properties)
status=0
for mc in 26.2 26.3 1.21.1; do
	for loader in fabric neoforge; do
		label=Fabric
		[[ $loader == neoforge ]] && label=NeoForge
		name="Bellringer $mc $label"
		mods="$INSTANCES/$name/minecraft/mods"
		[[ -d $mods ]] || { echo "$name: no such instance"; continue; }
		jar="bellringer-$loader-$version-mc$mc.jar"
		source="Готовый мод/$version/$jar"
		[[ -f $source ]] || { echo "$name: not built: $source"; status=1; continue; }
		# Other versions of the mod are moved aside, to the instance's old-mods: with one locked by a running game,
		# nothing new is put beside it (two copies of the mod would keep the game from starting).
		locked=0
		for old in "$mods"/bellringer-*.jar; do
			[[ -f $old && $(basename "$old") != "$jar" ]] || continue
			mkdir -p "$INSTANCES/$name/old-mods"
			mv -f "$old" "$INSTANCES/$name/old-mods/" || locked=1
		done
		if [[ $locked == 0 ]] && cp -f "$source" "$mods/"; then
			echo "$name: $jar"
		else
			echo "$name: the mod's jar is locked, close the game"
			status=1
		fi
	done
done
exit $status
