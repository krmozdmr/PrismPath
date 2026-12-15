<#
.SYNOPSIS
    Baut PrismPath (Server + Web-Version) und installiert es auf einem eigenen Server.

.DESCRIPTION
    Läuft auf dem Rechner des Server-Besitzers. Baut lokal, lädt das Archiv
    per scp hoch und startet deploy/remote-install.sh per ssh. Der Server
    holt sich selbst nie Code; Zugang hat nur, wer den SSH-Schlüssel hat.
    Adresse, Schlüssel und Domain stehen nicht im Repo, sondern werden hier
    übergeben.

.EXAMPLE
    .\deploy\deploy.ps1 -Server ubuntu@203.0.113.7 -Key $HOME\.ssh\oracle.key -Domain prismpath.duckdns.org

.EXAMPLE
    # Domain ist auf dem Server gespeichert; nur neu bauen und hochladen
    .\deploy\deploy.ps1 -Server ubuntu@203.0.113.7 -Key $HOME\.ssh\oracle.key
#>
param(
    [Parameter(Mandatory = $true)] [string] $Server,
    [Parameter(Mandatory = $true)] [string] $Key,
    [string] $Domain = "",
    [int] $Port = 8090,
    # nur bauen und packen, nichts hochladen
    [switch] $BuildOnly
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root "build\deploy"

function Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Run($exe, [string[]] $arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "$exe ist fehlgeschlagen (Exit $LASTEXITCODE)" }
}

if ($Domain -and $Domain -notmatch '^[A-Za-z0-9.-]+$') { throw "Ungültige Domain: $Domain" }
if (-not $BuildOnly -and -not (Test-Path $Key)) { throw "SSH-Schlüssel nicht gefunden: $Key" }

Step "Bauen (Server und Web-Version)"
Push-Location $root
try {
    Run ".\gradlew.bat" @("--console=plain", "-q", "build", "server:installDist", "html:dist")
} finally {
    Pop-Location
}

Step "Packen"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force (Join-Path $out "stage") | Out-Null
Copy-Item -Recurse (Join-Path $root "server\build\install\server") (Join-Path $out "stage\server")
Copy-Item -Recurse (Join-Path $root "html\build\dist") (Join-Path $out "stage\web")
$archive = Join-Path $out "prismpath.tar.gz"
Run "tar" @("-czf", $archive, "-C", (Join-Path $out "stage"), "server", "web")
# das Skript muss auf Linux LF-Zeilenenden haben, egal wie git es ausgecheckt hat
$installer = Join-Path $out "prismpath-install.sh"
$text = [IO.File]::ReadAllText((Join-Path $PSScriptRoot "remote-install.sh")) -replace "`r`n", "`n"
[IO.File]::WriteAllText($installer, $text, (New-Object Text.UTF8Encoding($false)))
$size = [math]::Round((Get-Item $archive).Length / 1MB, 1)
Write-Host "Archiv: $archive ($size MB)"

if ($BuildOnly) { return }

Step "Hochladen nach $Server"
Run "scp" @("-i", $Key, "-q", $archive, $installer, "${Server}:~/")

Step "Installieren"
$envs = "PORT=$Port"
if ($Domain) { $envs += " DOMAIN=$Domain" }
Run "ssh" @("-i", $Key, "-t", $Server, "sudo $envs bash ~/prismpath-install.sh ~/prismpath.tar.gz && rm -f ~/prismpath-install.sh")
