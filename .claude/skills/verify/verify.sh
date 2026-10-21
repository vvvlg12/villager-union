#!/bin/bash
# Verification of the mod, one line per step in build/verify/verify.log, then DONE.
#   verify.sh            full: Fabric unit + client game tests, NeoForge smoke, then all jars (~45 min)
#   verify.sh quick A,B  only these client game tests, on Fabric 26.3 and 26.2
#   verify.sh neo        only the NeoForge smoke on both versions, then all jars
# Run it hidden (see SKILL.md): a visible console freezes when clicked into.
cd "$(dirname "$0")/../../.." || exit 1
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot"
OUT=build/verify
mkdir -p $OUT
: > $OUT/verify.log
step() {
	local name=$1; shift
	./gradlew "$@" -Pfairtrade.acceptEula --console=plain > "$OUT/$name.log" 2>&1
	local code=$?
	# The NeoForge smoke stops the server cleanly even when a check fails: gradle's exit 0 is not enough.
	if [[ $name == neo-* && $code == 0 ]] && ! grep -q "SMOKE PASSED" "$OUT/$name.log"; then
		code=smoke-failed
	fi
	echo "$name exit $code $(date +%H:%M)" >> $OUT/verify.log
}
neo() {
	step neo-$1-setup :neoforge-$1:runServer -Pfairtrade.smoke=setup
	step neo-$1-reload :neoforge-$1:runServer -Pfairtrade.smoke=reload
	step neo-$1-client :neoforge-$1:runClient -Pfairtrade.smoke=client
}
case "$1" in
	quick)
		for mc in 26.3 26.2; do
			step fabric-$mc :fabric-$mc:runClientGameTest -Pfairtrade.tests=$2
		done
		;;
	neo)
		for mc in 26.2 26.3; do neo $mc; done
		step assemble assemble --continue
		;;
	*)
		for mc in 26.2 26.3; do
			step fabric-$mc :fabric-$mc:test :fabric-$mc:runClientGameTest
			neo $mc
		done
		step assemble assemble --continue
		;;
esac
echo DONE >> $OUT/verify.log
