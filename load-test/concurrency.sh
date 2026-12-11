#!/usr/bin/env bash
# Test de concurrence : 20 validations simultanees du meme versement d'epargne.
# Un service correct n'en accepte qu'une et ne credite l'epargne qu'une fois.
set -u
API=${API:-http://127.0.0.1:8080}
CONFIG="$1"
MEMBER_ID=$(curl -s -H 'Content-Type: application/json' \
  -d '{"nom":"Concurrence","prenom":"Test","couriel":"concurrence@charge.test","telephone":"620000001"}' \
  "$API/api/membres" | jq -r '.id')
PAYMENT_ID=$(curl -s -H 'Content-Type: application/json' -d "{\"membreId\":\"$MEMBER_ID\",\"montant\":10000}" \
  "$API/api/versements/epargne" | jq -r '.id')
before=$(curl -s "$API/api/membres/$MEMBER_ID" | jq -r '.epargne')
seq 20 | xargs -P 20 -I{} curl -s -o /dev/null -w '%{http_code}\n' -X POST "$API/api/versements/$PAYMENT_ID/accepter" > load-test/concurrency.txt
after=$(curl -s "$API/api/membres/$MEMBER_ID" | jq -r '.epargne')
accepted=$(grep -c '^200$' load-test/concurrency.txt)
echo "accepted=$accepted before=$before after=$after" > load-test/concurrency_result.txt
echo "::notice title=Concurrence $CONFIG::20 validations simultanees du meme versement de 10000 FCFA : $accepted acceptee(s) (attendu 1). Epargne avant $before, apres $after (attendu +10000)."
