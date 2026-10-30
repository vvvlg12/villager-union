#!/bin/bash
# Verification of the mod, one line per step in build/verify/verify.log, then DONE.
#   verify.sh            full: data check, Fabric unit + client game tests, NeoForge smoke (1.21.1 too), 1.21.1 unit tests,
#                        then all jars (~45 min)
#   verify.sh quick A,B  only these client game tests, on Fabric 26.3 and 26.2
#   verify.sh neo        only the NeoForge smoke on all three versions, then all jars
#   verify.sh data       only the data check (blocks, tags, blueprints against each game version)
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
data() {
	step data --continue :fabric-26.2:checkData :fabric-26.3:checkData :fabric-1.21.1:checkData \
		:neoforge-26.2:checkData :neoforge-26.3:checkData :neoforge-1.21.1:checkData
}
case "$1" in
	quick)
		for mc in 26.3 26.2; do
			step fabric-$mc :fabric-$mc:runClientGameTest -Pfairtrade.tests=$2
		done
		;;
	neo)
		for mc in 26.2 26.3 1.21.1; do neo $mc; done
		step assemble assemble --continue
		;;
	data)
		data
		;;
	*)
		data
		for mc in 26.2 26.3; do
			step fabric-$mc :fabric-$mc:test :fabric-$mc:runClientGameTest
			neo $mc
		done
		step fabric-1.21.1 :fabric-1.21.1:test
		neo 1.21.1
		step assemble assemble --continue
		;;
esac
echo DONE >> $OUT/verify.log
