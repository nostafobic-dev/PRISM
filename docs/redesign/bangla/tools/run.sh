#!/bin/bash
# run.sh <tag en|bn> [tests…]
S=/tmp/claude-0/s/878759448097/scratchpad; tag=$1; shift; cd $S/proto; export ANDROID_HOME=/root/android-sdk QEFTO_README_SHOTS=1 QEFTO_BN_FONTS=$S/fonts/cut2 QEFTO_BN_FONT=anek
[ $tag != en ] && export QEFTO_BN=1 QEFTO_BN_TAG=$tag QEFTO_BN_TABLE=$S/bn.tsv
a=(); for t in "${@:-*Lang*}"; do a+=(--tests "$t"); done
(time timeout 1500 ./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest "${a[@]}" --rerun --continue --console=plain) > $S/run-$tag.log 2>&1
grep -E '^e:|FAILED|tests completed|real|BUILD' $S/run-$tag.log | head -40
