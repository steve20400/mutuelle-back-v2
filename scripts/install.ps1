# =============================================================================
# Installation complète de l'environnement de l'API Mutuelle (Windows)
# =============================================================================
# Double-cliquer sur install.bat, ou dans PowerShell :
#     .\scripts\install.ps1              (dépôt)
#     .\install.ps1                      (kit portable)
# Options : -Reset (base de développement effacée), -Stop, -Help
#
# Mêmes étapes que install.sh : Docker vérifié, .env préparé, premier port libre
# de chaque liste retenu, images chargées (kit) ou construites (dépôt), démarrage,
# attente de l'API, puis résumé des adresses et des comptes de test.
param(
    [switch]$Reset,
    [switch]$Stop,
    [switch]$Help
)
$ErrorActionPreference = 'Stop'

if ($Help) { Get-Content $PSCommandPath -TotalCount 11 | ForEach-Object { $_ -replace '^# ?', '' }; exit 0 }

# --- Emplacements -------------------------------------------------------------
$ScriptDir = Split-Path -Parent $PSCommandPath
if (Test-Path (Join-Path $ScriptDir 'docker-compose.yml')) { $RootDir = $ScriptDir }
else { $RootDir = Split-Path -Parent $ScriptDir }
Set-Location $RootDir
$ImagesArchive = Join-Path $RootDir 'images\mutuelle-images.tar.gz'
$StartupTimeout = 300

function Write-Step([string]$text)  { Write-Host ""; Write-Host "==> $text" -ForegroundColor Cyan }
function Write-Info([string]$text)   { Write-Host "    $text" }
function Write-Warn([string]$text) { Write-Host "    ATTENTION : $text" -ForegroundColor Yellow }
function Stop-Install([string]$text)  { Write-Host "ERREUR : $text" -ForegroundColor Red; exit 1 }

if ($Stop) { docker compose down; exit 0 }

# --- Lecture et écriture de .env ----------------------------------------------
function Get-EnvVar([string]$name) {
    $line = Get-Content .env -ErrorAction SilentlyContinue | Where-Object { $_ -match "^$name=" } | Select-Object -Last 1
    if ($line) { return $line.Substring($name.Length + 1) } else { return '' }
}
function Set-EnvVar([string]$name, [string]$value) {
    $lines = @(Get-Content .env)
    $found = $false
    $lines = $lines | ForEach-Object { if ($_ -match "^$name=") { $found = $true; "$name=$value" } else { $_ } }
    if (-not $found) { $lines += "$name=$value" }
    # UTF-8 sans BOM : Docker Compose lit le fichier tel quel
    [System.IO.File]::WriteAllLines((Join-Path $RootDir '.env'), [string[]]$lines, (New-Object System.Text.UTF8Encoding $false))
}

# --- Ports --------------------------------------------------------------------
function Test-PortFree([int]$port) {
    $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Any, $port)
    try { $listener.Start(); $listener.Stop(); return $true } catch { return $false }
}
function Select-Port([string]$listVar, [string]$portVar, [string]$label) {
    $candidates = Get-EnvVar $listVar
    if (-not $candidates) { Stop-Install "$listVar est vide dans .env" }
    $ports = $candidates.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ }
    foreach ($port in $ports) {
        if (Test-PortFree ([int]$port)) {
            Set-EnvVar $portVar $port
            if ($port -ne $ports[0]) { Write-Warn "$label : port(s) précédent(s) occupé(s), port $port retenu" }
            else { Write-Info "$label : port $port" }
            return
        }
    }
    Stop-Install "$label : aucun port libre parmi $candidates. Libérez-en un ou complétez $listVar dans .env"
}

# =============================================================================
Write-Step '1/6 Vérification de Docker'
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Stop-Install "Docker Desktop n'est pas installé : https://docs.docker.com/desktop/setup/install/windows-install/"
}
docker info *> $null
if ($LASTEXITCODE -ne 0) { Stop-Install 'Docker Desktop est installé mais ne répond pas : lancez-le, attendez la baleine verte, puis relancez.' }
docker compose version *> $null
if ($LASTEXITCODE -ne 0) { Stop-Install 'Docker Compose est absent : mettez Docker Desktop à jour.' }
Write-Info (docker --version)
Write-Info (docker compose version)

# =============================================================================
Write-Step '2/6 Fichier de configuration .env'
if (-not (Test-Path .env)) {
    if (-not (Test-Path .env.example)) { Stop-Install ".env.example introuvable dans $RootDir" }
    Copy-Item .env.example .env
    $bytes = New-Object byte[] 48
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    Set-EnvVar 'SECURITY_JWT_SECRET' (($bytes | ForEach-Object { $_.ToString('x2') }) -join '')
    Write-Info '.env créé à partir de .env.example (clé JWT générée)'
} else {
    Write-Info '.env existant conservé'
    $exampleLines = @(Get-Content .env.example | Where-Object { $_ -match '^[A-Z_][A-Z0-9_]*=' })
    function Get-ExampleVar([string]$name) {
        $line = $exampleLines | Where-Object { $_ -match "^$name=" } | Select-Object -Last 1
        if ($line) { return $line.Substring($name.Length + 1) } else { return '' }
    }
    # .env créé avant le passage à PostgreSQL (version 1.4.0) : ports et options MySQL
    if (Select-String -Path .env -Pattern '^DB_ROOT_PASSWORD=' -Quiet) {
        foreach ($key in @('DB_PORTS', 'DB_PORT', 'DB_OPTIONS')) { Set-EnvVar $key (Get-ExampleVar $key) }
        $kept = @(Get-Content .env | Where-Object { $_ -notmatch '^DB_ROOT_PASSWORD=' })
        [System.IO.File]::WriteAllLines((Join-Path $RootDir '.env'), [string[]]$kept, (New-Object System.Text.UTF8Encoding $false))
        Write-Info ".env de l'époque MySQL adapté à PostgreSQL (ports et options de la base)"
    }
    # .env créé avant la tâche T0 : le jeton n'était pas exigé, et la clé pouvait être vide
    if (Select-String -Path .env -Pattern '^SECURITY_JWT_REQUIRED=false' -Quiet) {
        Set-EnvVar 'SECURITY_JWT_REQUIRED' 'true'
        Write-Info 'jeton désormais exigé (SECURITY_JWT_REQUIRED=true)'
    }
    if (Select-String -Path .env -Pattern '^SECURITY_JWT_SECRET=$' -Quiet) {
        $newSecret = New-Object byte[] 48
        [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($newSecret)
        Set-EnvVar 'SECURITY_JWT_SECRET' (($newSecret | ForEach-Object { $_.ToString('x2') }) -join '')
        Write-Info 'clé de signature JWT générée'
    }
    # Version de l'API toujours celle du dépôt, et réglages apparus depuis ajoutés
    Set-EnvVar 'API_VERSION' (Get-ExampleVar 'API_VERSION')
    $added = @()
    foreach ($line in $exampleLines) {
        $key = $line.Substring(0, $line.IndexOf('='))
        if (-not (Select-String -Path .env -Pattern "^$key=" -Quiet)) {
            Set-EnvVar $key (Get-ExampleVar $key)
            $added += $key
        }
    }
    if ($added.Count -gt 0) { Write-Info ("réglages ajoutés depuis .env.example : " + ($added -join ' ')) }
}

# =============================================================================
Write-Step '3/6 Choix des ports'
if (docker compose ps -q 2>$null) {
    Write-Info "Arrêt de l'environnement déjà lancé (les données sont conservées)"
    docker compose down *> $null
}
Select-Port 'API_PORTS' 'API_PORT' 'API'
Select-Port 'DB_PORTS' 'DB_PORT' 'PostgreSQL'
Select-Port 'ADMINER_PORTS' 'ADMINER_PORT' 'Adminer'

# =============================================================================
Write-Step '4/6 Images Docker'
$BuildOption = '--build'
if (Test-Path $ImagesArchive) {
    $apiVersion = Get-EnvVar 'API_VERSION'
    if (-not $apiVersion) { $apiVersion = 'local' }
    docker image inspect "mutuelle-api:$apiVersion" *> $null
    if ($LASTEXITCODE -eq 0) { Write-Info 'Images déjà chargées' }
    else {
        Write-Info 'Chargement des images du kit (sans Internet, une à deux minutes)'
        docker load -i $ImagesArchive
        if ($LASTEXITCODE -ne 0) { Stop-Install 'chargement des images impossible' }
    }
    $BuildOption = '--no-build'
} elseif (-not (Test-Path Dockerfile)) {
    Stop-Install 'ni images\mutuelle-images.tar.gz ni Dockerfile : kit incomplet'
} else {
    Write-Info "Construction de l'image de l'API (première fois : plusieurs minutes)"
}

# =============================================================================
Write-Step '5/6 Démarrage de PostgreSQL, de l''API et d''Adminer'
if ($Reset) {
    Write-Warn 'base de développement effacée (-Reset)'
    docker compose down -v *> $null
}
docker compose up -d $BuildOption
if ($LASTEXITCODE -ne 0) { Stop-Install 'docker compose up a échoué (message ci-dessus)' }

$ApiPort = Get-EnvVar 'API_PORT'
Write-Info "Attente de l'API sur le port $ApiPort ($StartupTimeout s au plus)"
$started = Get-Date
while ($true) {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -TimeoutSec 5 "http://localhost:$ApiPort/api/hello"
        if ($response.StatusCode -eq 200) { break }
    } catch { }
    if (((Get-Date) - $started).TotalSeconds -ge $StartupTimeout) {
        docker compose logs --tail 40 api
        Stop-Install "l'API n'a pas répondu en $StartupTimeout s (journal ci-dessus)"
    }
    Start-Sleep -Seconds 3
}
Write-Info ("API prête en {0:N0} s" -f ((Get-Date) - $started).TotalSeconds)

# =============================================================================
Write-Step '6/6 Environnement prêt'
$ip = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
       Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' -and $_.InterfaceAlias -notmatch 'vEthernet|WSL|Docker' } |
       Select-Object -First 1).IPAddress
if (-not $ip) { $ip = 'ADRESSE_IP_DU_PC' }
Write-Host @"

    API                 http://localhost:$ApiPort/api/hello
    Documentation       http://localhost:$ApiPort/swagger-ui.html
    Adminer (base)      http://localhost:$(Get-EnvVar 'ADMINER_PORT')   système PostgreSQL, serveur db, utilisateur $(Get-EnvVar 'DB_USER')
    PostgreSQL          localhost:$(Get-EnvVar 'DB_PORT')   base $(Get-EnvVar 'DB_NAME')

    Application mobile : dans le fichier .env du dépôt mobile
        EXPO_PUBLIC_API_URLS=http://${ip}:$ApiPort
    (le téléphone et ce PC doivent être sur le même réseau Wi-Fi)

    Comptes de test (mot de passe Test2026!) :
        Bureau   secretaire.general@mutuelle.test   tresorier@mutuelle.test
                 president@mutuelle.test            commissaire@mutuelle.test
        Membre   ernest.mballa@mutuelle.test (et les autres membres du README)

    Arrêter : install.ps1 -Stop     Repartir de zéro : install.ps1 -Reset
"@
