#!/usr/bin/env bash
# Lance moniteur + superviseur + N philosophes en local (sans Docker).
# Usage : scripts/run-local.sh <mode> [N]
#   mode : spoiled | supervisor-naive | supervisor-nolock | supervisor-lock | token | zookeeper
# (le mode zookeeper demande un ZooKeeper sur localhost:2181 : docker run -p 2181:2181 zookeeper:3.9)
set -e
cd "$(dirname "$0")/.."
MODE=${1:-spoiled}
N=${2:-5}
mvn -q -DskipTests package
trap 'kill 0' INT TERM EXIT
java -jar monitor-service/target/monitor-service.jar --server.port=8090 --monitor.philosophers=$N &
java -jar supervisor-service/target/supervisor-service.jar --supervisor.forks=$N &
for i in $(seq 0 $((N-1))); do
  java -jar philosopher-service/target/philosopher-service.jar \
    --server.port=$((8100+i)) --philosopher.id=$i --philosopher.count=$N --philosopher.mode=$MODE &
done
echo "Tableau de bord : http://localhost:8090   (Ctrl+C pour tout arrêter)"
wait
