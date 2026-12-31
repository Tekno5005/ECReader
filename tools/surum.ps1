<#
.SYNOPSIS
  ECReader sürümü hazırlar: GitHub'daki main'i derler, imzalar ve taslak sürüm olarak yükler.

.DESCRIPTION
  tools\surum.ps1            APK'ları hazırlar, GitHub'a taslak olarak yükler (kimse göremez).
  tools\surum.ps1 -Yayimla   Telefonda denenen taslağı herkese açar ve v<sürüm> etiketini koyar.

  İmza anahtarı depo dışında, %USERPROFILE%\.ecreader\release.jks dosyasındadır; yoksa ilk çalıştırmada oluşturulur.
  Şifre her seferinde sorulur, hiçbir yere yazılmaz. Ayrıntılar: docs\gelistirme.md
#>
param([switch]$Yayimla)

$ErrorActionPreference = 'Stop'
$repo = 'Tekno5005/ECReader'
$key = Join-Path $env:USERPROFILE '.ecreader\release.jks'

function Assert-Ok([string]$What) { if ($LASTEXITCODE -ne 0) { throw "$What başarısız oldu (kod $LASTEXITCODE)." } }

function Read-Secret([string]$Prompt) {
    (New-Object System.Net.NetworkCredential('', (Read-Host $Prompt -AsSecureString))).Password
}

# Yerel klasör değil GitHub'daki main derlenir: yarım kalmış veya gönderilmemiş iş sürüme girmez.
$work = Join-Path $env:TEMP ('ecreader-surum-' + [guid]::NewGuid().ToString('N').Substring(0, 8))
git clone --quiet --depth 1 --branch main "https://github.com/$repo.git" $work
Assert-Ok 'Depoyu alma'
$pushed = $false
try {
    Push-Location $work
    $pushed = $true
    $commit = git rev-parse HEAD
    $version = [regex]::Match((Get-Content app\build.gradle.kts -Raw), 'versionName = "([^"]+)"').Groups[1].Value
    if (-not $version) { throw 'versionName okunamadı.' }
    $tag = "v$version"

    $releases = gh release list --repo $repo --limit 100 --json tagName,isDraft | ConvertFrom-Json
    Assert-Ok 'GitHub sürümlerini okuma (gh auth login gerekebilir)'
    $current = $releases | Where-Object { $_.tagName -eq $tag }

    if ($Yayimla) {
        if (-not $current) { throw "$tag taslağı yok; önce tools\surum.ps1 çalıştırın." }
        if (-not $current.isDraft) { throw "$tag zaten yayımlanmış." }
        if ((Read-Host "$tag telefonda denendi ve herkese açılsın mı? (evet)") -ne 'evet') { Write-Host 'Vazgeçildi.'; return }
        gh release edit $tag --repo $repo --draft=false --latest
        Assert-Ok 'Yayımlama'
        Write-Host "Yayımlandı: https://github.com/$repo/releases/latest"
        return
    }
    if ($current -and -not $current.isDraft) { throw "$tag yayımlanmış; versionCode ve versionName değerlerini artırın." }
    $notes = "docs\surum-notlari\$version.md"
    if (-not (Test-Path $notes)) { throw "$notes yok; önce sürüm notunu yazın." }

    if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $tools = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') -Directory |
        Where-Object { $_.Name -match '^\d+(\.\d+)+$' } | Sort-Object { [version]$_.Name } | Select-Object -Last 1
    $apksigner = Join-Path $tools.FullName 'apksigner.bat'

    if (Test-Path $key) {
        $env:ECREADER_KEY_PASS = Read-Secret 'İmza anahtarının şifresi'
    } else {
        Write-Host "İmza anahtarı oluşturulacak: $key"
        $first = Read-Secret 'Yeni şifre (en az 12 karakter; kaybolursa uygulama güncellenemez)'
        if ($first.Length -lt 12) { throw 'Şifre en az 12 karakter olmalı.' }
        if ($first -cne (Read-Secret 'Yeni şifre, tekrar')) { throw 'Şifreler aynı değil.' }
        $env:ECREADER_KEY_PASS = $first
        New-Item -ItemType Directory -Force (Split-Path $key) | Out-Null
        $keytool = 'keytool'
        if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe' }
        & $keytool -genkeypair -keystore $key -storetype PKCS12 -alias ecreader -keyalg RSA -keysize 4096 `
            -validity 10950 -dname 'CN=ECReader' -storepass:env ECREADER_KEY_PASS
        Assert-Ok 'Anahtar oluşturma'
    }

    .\gradlew.bat --no-daemon :app:assembleRelease :lncrawl-plugin:assembleRelease :manga-plugin:assembleRelease :calis-plugin:assembleRelease
    Assert-Ok 'Derleme'

    $out = Join-Path $env:USERPROFILE "ECReader-surum\$version"
    New-Item -ItemType Directory -Force $out | Out-Null
    $modules = [ordered]@{ 'app' = 'ECReader'; 'lncrawl-plugin' = 'ECReader-lncrawl-eklentisi'; 'manga-plugin' = 'ECReader-manga-eklentisi'; 'calis-plugin' = 'ECReader-calis-eklentisi' }
    $files = foreach ($module in $modules.GetEnumerator()) {
        $apk = Join-Path $out "$($module.Value)-$version.apk"
        & $apksigner sign --ks $key --ks-key-alias ecreader --ks-pass env:ECREADER_KEY_PASS --v4-signing-enabled false `
            --out $apk "$($module.Key)\build\outputs\apk\release\$($module.Key)-release-unsigned.apk" | Out-Host
        Assert-Ok 'İmzalama'
        & $apksigner verify $apk | Out-Host
        Assert-Ok 'İmza denetimi'
        $apk
    }

    if ($current) {
        gh release edit $tag --repo $repo --target $commit --notes-file $notes | Out-Null
        Assert-Ok 'Taslağı güncelleme'
        gh release upload $tag $files --repo $repo --clobber
    } else {
        gh release create $tag $files --repo $repo --draft --target $commit --title "ECReader $version" --notes-file $notes
    }
    Assert-Ok 'GitHub taslağına yükleme'
    Write-Host "`nTaslak hazır (henüz kimse göremez). APK'lar: $out"
    Write-Host 'Telefonda deneyin; sorun yoksa: tools\surum.ps1 -Yayimla'
    Write-Host "Anahtarı ve şifresini yedekleyin: $key"
} finally {
    Remove-Item Env:\ECREADER_KEY_PASS -ErrorAction SilentlyContinue
    if ($pushed) { Pop-Location }
    Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
}
