# =============================================================================
# Installation complète de l'environnement de l'API Mutuelle (Windows)
# =============================================================================
# Double-cliquer sur installer.bat, ou dans PowerShell :
#     .\scripts\installer.ps1            (dépôt)
#     .\installer.ps1                    (kit portable)
# Options : -Reinitialiser (base de développement effacée), -Arreter, -Aide
#
# Mêmes étapes que installer.sh : Docker vérifié, .env préparé, premier port libre
# de chaque liste retenu, images chargées (kit) ou construites (dépôt), démarrage,
# attente de l'API, puis résumé des adresses et des comptes de test.
param(
    [switch]$Reinitialiser,
    [switch]$Arreter,
    [switch]$Aide
)
$ErrorActionPreference = 'Stop'

if ($Aide) { Get-Content $PSCommandPath -TotalCount 11 | ForEach-Object { $_ -replace '^# ?', '' }; exit 0 }

# --- Emplacements -------------------------------------------------------------
$DossierScript = Split-Path -Parent $PSCommandPath
if (Test-Path (Join-Path $DossierScript 'docker-compose.yml')) { $Racine = $DossierScript }
else { $Racine = Split-Path -Parent $DossierScript }
Set-Location $Racine
$ArchiveImages = Join-Path $Racine 'images\mutuelle-images.tar.gz'
$DelaiDemarrage = 300

function Etape([string]$texte)  { Write-Host ""; Write-Host "==> $texte" -ForegroundColor Cyan }
function Info([string]$texte)   { Write-Host "    $texte" }
function Alerte([string]$texte) { Write-Host "    ATTENTION : $texte" -ForegroundColor Yellow }
function Echec([string]$texte)  { Write-Host "ERREUR : $texte" -ForegroundColor Red; exit 1 }

if ($Arreter) { docker compose down; exit 0 }

# --- Lecture et écriture de .env ----------------------------------------------
function Lire-Variable([string]$nom) {
    $ligne = Get-Content .env -ErrorAction SilentlyContinue | Where-Object { $_ -match "^$nom=" } | Select-Object -Last 1
    if ($ligne) { return $ligne.Substring($nom.Length + 1) } else { return '' }
}
function Ecrire-Variable([string]$nom, [string]$valeur) {
    $lignes = @(Get-Content .env)
    $trouve = $false
    $lignes = $lignes | ForEach-Object { if ($_ -match "^$nom=") { $trouve = $true; "$nom=$valeur" } else { $_ } }
    if (-not $trouve) { $lignes += "$nom=$valeur" }
    # UTF-8 sans BOM : Docker Compose lit le fichier tel quel
    [System.IO.File]::WriteAllLines((Join-Path $Racine '.env'), [string[]]$lignes, (New-Object System.Text.UTF8Encoding $false))
}

# --- Ports --------------------------------------------------------------------
function Test-PortLibre([int]$port) {
    $ecoute = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Any, $port)
    try { $ecoute.Start(); $ecoute.Stop(); return $true } catch { return $false }
}
function Choisir-Port([string]$nomListe, [string]$nomPort, [string]$libelle) {
    $liste = Lire-Variable $nomListe
    if (-not $liste) { Echec "$nomListe est vide dans .env" }
    $ports = $liste.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ }
    foreach ($port in $ports) {
        if (Test-PortLibre ([int]$port)) {
            Ecrire-Variable $nomPort $port
            if ($port -ne $ports[0]) { Alerte "$libelle : port(s) précédent(s) occupé(s), port $port retenu" }
            else { Info "$libelle : port $port" }
            return
        }
    }
    Echec "$libelle : aucun port libre parmi $liste. Libérez-en un ou complétez $nomListe dans .env"
}

# =============================================================================
Etape '1/6 Vérification de Docker'
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Echec "Docker Desktop n'est pas installé : https://docs.docker.com/desktop/setup/install/windows-install/"
}
docker info *> $null
if ($LASTEXITCODE -ne 0) { Echec 'Docker Desktop est installé mais ne répond pas : lancez-le, attendez la baleine verte, puis relancez.' }
docker compose version *> $null
if ($LASTEXITCODE -ne 0) { Echec 'Docker Compose est absent : mettez Docker Desktop à jour.' }
Info (docker --version)
Info (docker compose version)

# =============================================================================
Etape '2/6 Fichier de configuration .env'
if (-not (Test-Path .env)) {
    if (-not (Test-Path .env.example)) { Echec ".env.example introuvable dans $Racine" }
    Copy-Item .env.example .env
    $octets = New-Object byte[] 48
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($octets)
    Ecrire-Variable 'SECURITE_JWT_SECRET' (($octets | ForEach-Object { $_.ToString('x2') }) -join '')
    Info '.env créé à partir de .env.example (clé JWT générée)'
} else {
    Info '.env existant conservé'
}

# =============================================================================
Etape '3/6 Choix des ports'
if (docker compose ps -q 2>$null) {
    Info "Arrêt de l'environnement déjà lancé (les données sont conservées)"
    docker compose down *> $null
}
Choisir-Port 'API_PORTS' 'API_PORT' 'API'
Choisir-Port 'DB_PORTS' 'DB_PORT' 'MySQL'
Choisir-Port 'ADMINER_PORTS' 'ADMINER_PORT' 'Adminer'

# =============================================================================
Etape '4/6 Images Docker'
$OptionConstruction = '--build'
if (Test-Path $ArchiveImages) {
    $version = Lire-Variable 'API_VERSION'
    if (-not $version) { $version = 'local' }
    docker image inspect "mutuelle-api:$version" *> $null
    if ($LASTEXITCODE -eq 0) { Info 'Images déjà chargées' }
    else {
        Info 'Chargement des images du kit (sans Internet, une à deux minutes)'
        docker load -i $ArchiveImages
        if ($LASTEXITCODE -ne 0) { Echec 'chargement des images impossible' }
    }
    $OptionConstruction = '--no-build'
} elseif (-not (Test-Path Dockerfile)) {
    Echec 'ni images\mutuelle-images.tar.gz ni Dockerfile : kit incomplet'
} else {
    Info "Construction de l'image de l'API (première fois : plusieurs minutes)"
}

# =============================================================================
Etape '5/6 Démarrage de MySQL, de l''API et d''Adminer'
if ($Reinitialiser) {
    Alerte 'base de développement effacée (-Reinitialiser)'
    docker compose down -v *> $null
}
docker compose up -d $OptionConstruction
if ($LASTEXITCODE -ne 0) { Echec 'docker compose up a échoué (message ci-dessus)' }

$ApiPort = Lire-Variable 'API_PORT'
Info "Attente de l'API sur le port $ApiPort ($DelaiDemarrage s au plus)"
$debut = Get-Date
while ($true) {
    try {
        $reponse = Invoke-WebRequest -UseBasicParsing -TimeoutSec 5 "http://localhost:$ApiPort/api/hello"
        if ($reponse.StatusCode -eq 200) { break }
    } catch { }
    if (((Get-Date) - $debut).TotalSeconds -ge $DelaiDemarrage) {
        docker compose logs --tail 40 api
        Echec "l'API n'a pas répondu en $DelaiDemarrage s (journal ci-dessus)"
    }
    Start-Sleep -Seconds 3
}
Info ("API prête en {0:N0} s" -f ((Get-Date) - $debut).TotalSeconds)

# =============================================================================
Etape '6/6 Environnement prêt'
$ip = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
       Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' -and $_.InterfaceAlias -notmatch 'vEthernet|WSL|Docker' } |
       Select-Object -First 1).IPAddress
if (-not $ip) { $ip = 'ADRESSE_IP_DU_PC' }
Write-Host @"

    API                 http://localhost:$ApiPort/api/hello
    Documentation       http://localhost:$ApiPort/swagger-ui.html
    Adminer (base)      http://localhost:$(Lire-Variable 'ADMINER_PORT')   serveur db, utilisateur $(Lire-Variable 'DB_USER')
    MySQL               localhost:$(Lire-Variable 'DB_PORT')   base $(Lire-Variable 'DB_NAME')

    Application mobile : dans le fichier .env du dépôt mobile
        EXPO_PUBLIC_API_URLS=http://${ip}:$ApiPort
    (le téléphone et ce PC doivent être sur le même réseau Wi-Fi)

    Comptes de test (mot de passe Test2026!) :
        Bureau   secretaire.general@mutuelle.test   tresorier@mutuelle.test
                 president@mutuelle.test            commissaire@mutuelle.test
        Membre   ernest.mballa@mutuelle.test (et les autres membres du README)

    Arrêter : installer.ps1 -Arreter     Repartir de zéro : installer.ps1 -Reinitialiser
"@
