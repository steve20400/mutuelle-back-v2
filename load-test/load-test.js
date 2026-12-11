// Montee en charge par paliers : 20, 50, 100 puis 200 utilisateurs simultanes,
// 90 secondes chacun. Chaque utilisateur virtuel joue un membre : connexion,
// lectures de son espace, parfois une demande d'epargne ou la liste complete
// des membres. Les comptes sont crees avant le test par create-accounts.sh.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { SharedArray } from 'k6/data';

const API = __ENV.API || 'http://127.0.0.1:8080';
const PASSWORD = 'MonMot2Passe!';
const accounts = new SharedArray('accounts', () => JSON.parse(open('/load-test/accounts.json')));

const STAGES = [
  { name: 'palier_020', vus: 20, start: '0s' },
  { name: 'palier_050', vus: 50, start: '100s' },
  { name: 'palier_100', vus: 100, start: '200s' },
  { name: 'palier_200', vus: 200, start: '300s' },
];

const scenarios = {};
// Un seuil par palier et par type de request force k6 a calculer ces sous-mesures
// dans le resume ; les seuils eux-memes ne servent qu'a les rendre visibles.
const thresholds = {};
for (const p of STAGES) {
  scenarios[p.name] = { executor: 'constant-vus', vus: p.vus, duration: '90s', startTime: p.start, gracefulStop: '10s' };
  thresholds[`http_req_duration{scenario:${p.name}}`] = ['p(95)<1500'];
  thresholds[`http_req_failed{scenario:${p.name}}`] = ['rate<0.01'];
  thresholds[`http_reqs{scenario:${p.name}}`] = ['count>0'];
  thresholds[`http_req_duration{scenario:${p.name},name:connexion}`] = ['p(95)<2000'];
  thresholds[`http_req_duration{scenario:${p.name},type:lecture}`] = ['p(95)<800'];
}
for (const name of ['connexion', 'exercice_en_cours', 'parametres', 'solde_total', 'versements_membre', 'liste_membres', 'demande_epargne']) {
  thresholds[`http_req_duration{name:${name}}`] = ['p(95)<2000'];
}

export const options = {
  scenarios,
  thresholds,
  discardResponseBodies: true,
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

const request = (name, type) => ({ tags: { name, type }, headers: { 'Content-Type': 'application/json' } });

export default function () {
  const account = accounts[(__VU - 1) % accounts.length];
  const r = http.post(`${API}/api/auth/login-membre`, JSON.stringify({ login: account.couriel, password: PASSWORD }), request('connexion', 'connexion'));
  check(r, { 'connexion acceptee': (x) => x.status === 200 });
  http.get(`${API}/api/exercices/en-cours`, request('exercice_en_cours', 'lecture'));
  http.get(`${API}/api/parametres`, request('parametres', 'lecture'));
  http.get(`${API}/api/membres/${account.id}/solde-total`, request('solde_total', 'lecture'));
  http.get(`${API}/api/versements/membre/${account.id}`, request('versements_membre', 'lecture'));
  if (Math.random() < 0.2) {
    http.post(`${API}/api/versements/epargne`, JSON.stringify({ membreId: account.id, montant: 1000 }), request('demande_epargne', 'ecriture'));
  }
  if (Math.random() < 0.05) {
    http.get(`${API}/api/membres`, request('liste_membres', 'lecture_lourde'));
  }
  sleep(1);
}

export function handleSummary(data) {
  return { '/load-test/summary.json': JSON.stringify(data) };
}
