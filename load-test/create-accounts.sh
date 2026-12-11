#!/usr/bin/env bash
# Cree les comptes fictifs de la montee en charge, par la route d'enregistrement
# du secretaire general, et les ecrit dans load-test/accounts.json pour k6.
set -u
API=${API:-http://127.0.0.1:8080}
COUNT=${ACCOUNT_COUNT:-200}
echo "[" > load-test/accounts.json
created=0
for i in $(seq 1 "$COUNT"); do
  n=$(printf '%04d' "$i")
  phone=$(printf '61%07d' "$i")
  id=$(curl -s -H 'Content-Type: application/json' \
    -d "{\"nom\":\"Charge\",\"prenom\":\"Compte $n\",\"couriel\":\"charge$n@charge.test\",\"telephone\":\"$phone\"}" \
    "$API/api/membres" | jq -r '.id // empty')
  if [ -n "$id" ]; then
    [ "$created" -gt 0 ] && echo "," >> load-test/accounts.json
    printf '{"id":"%s","couriel":"charge%s@charge.test"}' "$id" "$n" >> load-test/accounts.json
    created=$((created + 1))
  fi
done
echo "]" >> load-test/accounts.json
echo "$created comptes created sur $COUNT"
