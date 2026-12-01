param(
    [string]$OutputDirectory = (Join-Path (Get-Location) "entenmusic-signing")
)

$ErrorActionPreference = "Stop"

if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) {
    throw "Bitte zuerst ein JDK installieren. Das Programm keytool wurde nicht gefunden."
}

New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
$keystore = Join-Path $OutputDirectory "entenmusic-release.jks"
$payloadFile = Join-Path $OutputDirectory "entenmusic-signing-bundle.payload"
$secretFile = Join-Path $OutputDirectory "ENTENMUSIC_SIGNING_BUNDLE.txt"

if ((Test-Path $keystore) -or (Test-Path $payloadFile) -or (Test-Path $secretFile)) {
    throw "Im Zielordner liegen bereits Signaturdateien. Bitte einen leeren Ordner verwenden."
}

$random = [byte[]]::new(32)
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($random) } finally { $rng.Dispose() }
$password = [BitConverter]::ToString($random).Replace("-", "").ToLowerInvariant()
$alias = "entenmusic"

Write-Host "Erstelle den dauerhaften EntenMusic-Schlüssel ..."
$keytoolArgs = @(
    "-genkeypair", "-noprompt", "-v",
    "-keystore", $keystore,
    "-storetype", "JKS",
    "-storepass", $password,
    "-keypass", $password,
    "-alias", $alias,
    "-keyalg", "RSA", "-keysize", "4096", "-validity", "10000",
    "-dname", "CN=EntenMusic, O=EntenMedia, C=DE"
)
& keytool @keytoolArgs | Out-Null

if ($LASTEXITCODE -ne 0) {
    throw "Der Signaturschlüssel konnte nicht erstellt werden."
}

$keystoreBase64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore))
$payload = @(
    "ENTENMUSIC_SIGNING_BUNDLE_V1"
    $alias
    $password
    $password
    $keystoreBase64
) -join [Environment]::NewLine

$utf8 = [System.Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText($payloadFile, $payload, $utf8)
$secret = [Convert]::ToBase64String($utf8.GetBytes($payload))
[IO.File]::WriteAllText($secretFile, $secret, $utf8)

Write-Host ""
Write-Host "Fertig. Der Schlüssel wurde erstellt."
Write-Host "Einzige Datei für GitHub Actions:"
Write-Host $secretFile
Write-Host ""
Write-Host "GitHub: Repository → Settings → Secrets and variables → Actions"
Write-Host "Neues Repository secret: ENTENMUSIC_SIGNING_BUNDLE"
Write-Host "Den vollständigen Inhalt der TXT-Datei als Secret-Wert einfügen."
Write-Host ""
Write-Host "WICHTIG: Bewahre den gesamten Ordner sicher und dauerhaft auf."
Write-Host "Die Dateien enthalten den privaten Schlüssel und Zugangsdaten."
Write-Host "Nicht in GitHub-Dateien, Chats oder öffentliche Cloud-Ordner hochladen."
