"""Resume la montee en charge : un tableau par palier dans le resume de l'execution,
et des annotations publiques (lisibles sans connexion a GitHub)."""
import json
import os

CONFIG = os.environ.get("CONFIG", "?")
STARTUP_SECONDS = os.environ.get("STARTUP_SECONDS", "?")
K6_START = int(open("load-test/k6_start.txt").read().strip())
STAGES = [("palier_020", 20, 0), ("palier_050", 50, 100), ("palier_100", 100, 200), ("palier_200", 200, 300)]
ROUTES = ["connexion", "exercice_en_cours", "parametres", "solde_total", "versements_membre", "liste_membres", "demande_epargne"]

metrics = json.load(open("load-test/summary.json"))["metrics"]


def value(metric, stat):
    return (metrics.get(metric) or {}).get("values", {}).get(stat)


def ms(x):
    return "-" if x is None else f"{x:.0f}"


def percent(x, decimals=2):
    return "-" if x is None else f"{x:.{decimals}f} %"


def mb(x):
    return "-" if x is None else f"{x:.0f} Mo"


def memory_in_mb(text):
    """« 512.3MiB » ou « 1.2GiB » -> mégaoctets."""
    text = text.strip()
    if text.endswith("GiB"):
        return float(text[:-3]) * 1024
    if text.endswith("MiB"):
        return float(text[:-3])
    return 0.0


# CPU (en % d'un coeur : 200 % = deux coeurs pleins) et memoire, releves toutes les 3 s
samples = []
for line in open("load-test/stats.csv"):
    try:
        t, cpu, mem = line.strip().split(",", 2)
        samples.append((int(t), float(cpu.rstrip("%")), memory_in_mb(mem.split("/")[0])))
    except ValueError:
        continue

server_log = dict(entry.strip().split("=", 1) for entry in open("load-test/server_log.txt") if "=" in entry)

rows = []
for stage, vus, start in STAGES:
    count = value(f"http_reqs{{scenario:{stage}}}", "count") or 0
    failure_rate = value(f"http_req_failed{{scenario:{stage}}}", "rate")
    window = [r for r in samples if K6_START + start <= r[0] <= K6_START + start + 90]
    rows.append({
        "vus": vus,
        "requests": int(count),
        "throughput": count / 90,
        "failures": None if failure_rate is None else failure_rate * 100,
        "p95": value(f"http_req_duration{{scenario:{stage}}}", "p(95)"),
        "p95_login": value(f"http_req_duration{{scenario:{stage},name:connexion}}", "p(95)"),
        "p95_read": value(f"http_req_duration{{scenario:{stage},type:lecture}}", "p(95)"),
        "cpu": max((r[1] for r in window), default=None),
        "mem": max((r[2] for r in window), default=None),
    })

with open(os.environ.get("GITHUB_STEP_SUMMARY", "/dev/stdout"), "a") as summary:
    summary.write(f"## Montee en charge - serveur {CONFIG}\n\n")
    summary.write(f"- Demarrage de l'API : {STARTUP_SECONDS} s\n")
    summary.write(f"- Erreurs dans le journal du serveur : {server_log.get('server_errors')}\n")
    summary.write(f"- Arret pour manque de memoire (OOM) : {server_log.get('oom')}\n\n")
    summary.write("| Utilisateurs | Requetes | Req/s | Echecs | p95 global (ms) | p95 connexion (ms) | p95 lectures (ms) | CPU max | Memoire max |\n")
    summary.write("|---|---|---|---|---|---|---|---|---|\n")
    for row in rows:
        summary.write(f"| {row['vus']} | {row['requests']} | {row['throughput']:.1f} | {percent(row['failures'])} | {ms(row['p95'])} "
                      f"| {ms(row['p95_login'])} | {ms(row['p95_read'])} | {percent(row['cpu'], 0)} | {mb(row['mem'])} |\n")
    summary.write("\n### Temps de reponse par route (tous paliers, ms)\n\n| Route | Mediane | p95 | p99 | Max |\n|---|---|---|---|---|\n")
    for route in ROUTES:
        key = f"http_req_duration{{name:{route}}}"
        summary.write(f"| {route} | {ms(value(key, 'med'))} | {ms(value(key, 'p(95)'))} | {ms(value(key, 'p(99)'))} | {ms(value(key, 'max'))} |\n")

stages_txt = " | ".join(
    f"{row['vus']} u: {row['throughput']:.1f} req/s, echecs {percent(row['failures'])}, p95 {ms(row['p95'])} ms "
    f"(connexion {ms(row['p95_login'])}, lectures {ms(row['p95_read'])}), CPU {percent(row['cpu'], 0)}, mem {mb(row['mem'])}"
    for row in rows)
routes_txt = " | ".join(
    f"{r}: med {ms(value(f'http_req_duration{{name:{r}}}', 'med'))} / p95 {ms(value(f'http_req_duration{{name:{r}}}', 'p(95)'))}"
    f" / max {ms(value(f'http_req_duration{{name:{r}}}', 'max'))}"
    for r in ROUTES)
print(f"::notice title=Charge {CONFIG} - paliers::demarrage {STARTUP_SECONDS} s ; erreurs journal {server_log.get('server_errors')} ; "
      f"OOM {server_log.get('oom')} || {stages_txt}")
print(f"::notice title=Charge {CONFIG} - routes (ms)::{routes_txt}")
