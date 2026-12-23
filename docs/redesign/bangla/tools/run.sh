#!/bin/bash
# run.sh <tag en|bn> <font> [tests…]
S=/tmp/claude-0/s/893293192216/scratchpad; tag=$1; font=$2; shift 2; cd $S/proto; export ANDROID_HOME=/root/android-sdk QEFTO_README_SHOTS=1 QEFTO_BN_FONTS=$S/fonts/cut2 QEFTO_BN_FONT=$font
[ $tag != en ] && export QEFTO_BN=1 QEFTO_BN_TAG=$tag QEFTO_BN_TABLE=$S/bn.tsv
a=(); for t in "${@:-*Lang*}"; do a+=(--tests "$t"); done
(time timeout 590 ./gradlew -I tools/cloud/mirror.gradle :app:testDebugUnitTest "${a[@]}" --rerun --continue --console=plain) > $S/run-$tag.log 2>&1
grep -E '^e:|FAILED|tests completed|real|BUILD' $S/run-$tag.log | head -40
