#!/bin/bash
cd d:/learn/portofolio/crypto-portfolio-service
run() { # name endpoint rate
  k6 run -q -e ENDPOINT=$2 -e RATE=$3 -e DURATION=${4:-60s} --summary-export=results/$1.json load-test/read.js > results/$1.txt 2>&1
  echo "$1 exit=$?" >> results/ladder.log
}
: > results/ladder.log
run warm_v valuation 100 40s; run warm_h history 100 40s; run warm_d history_deep 20 40s
for r in 50 200 500 1000; do run v$r valuation $r; done
for r in 50 200 500; do run h$r history $r; done
for r in 5 20 50 100; do run d$r history_deep $r; done
echo DONE >> results/ladder.log
