<#
.SYNOPSIS
    Compila e assina ModMizin.apk (Java puro) sem Gradle.
.DESCRIPTION
    Precisa de JDK 17 (JAVA_HOME), SDK do Android (ANDROID_HOME) com platforms;android-33 e build-tools;33.0.2, e Python 3.
    O APK sai em saida\ModMizin.apk. Sem uma chave sua, uma de teste e criada em chave\ (fora do git).
#>
param(
    [string]$OutApk = "",
    # so para a bancada (ferramentas\mod_adbd_emulador.py): no emulador a 5555 ja e do proprio Android
    [int]$Porta = 5555
)

$ErrorActionPreference = "Stop"
$projDir = $PSScriptRoot
$targetRoot = Split-Path -Parent (Split-Path -Parent $projDir)
$toolsDir = Join-Path $targetRoot "binaries\tools"
$btVersao = "33.0.2"
if (Test-Path (Join-Path $toolsDir "android_sdk")) {
    # pasta de trabalho do autor: ferramentas e chave oficial ao lado do projeto
    $sdkDir = Join-Path $toolsDir "android_sdk"
    $jdkDir = (Get-ChildItem (Join-Path $toolsDir "jdk17") -Directory | Select-Object -First 1).FullName
    $buildDir = Join-Path $toolsDir "_modmizin_build"
    $keystore = Join-Path $toolsDir "modcarlinkit.jks"
    $senhaArq = Join-Path $toolsDir "modcarlinkit_senha.txt"
    $saida = Join-Path $targetRoot "binaries\ModMizin.apk"
} else {
    $sdkDir = $env:ANDROID_HOME
    $jdkDir = $env:JAVA_HOME
    if (-not $sdkDir -or -not (Test-Path $sdkDir)) { throw "Defina ANDROID_HOME com a pasta do SDK do Android" }
    if (-not $jdkDir -or -not (Test-Path $jdkDir)) { throw "Defina JAVA_HOME com a pasta do JDK 17" }
    $buildDir = Join-Path $projDir "saida\_build"
    $keystore = Join-Path $projDir "chave\teste.jks"
    $senhaArq = Join-Path $projDir "chave\teste_senha.txt"
    $saida = Join-Path $projDir "saida\ModMizin.apk"
}
$btDir = Join-Path $sdkDir "build-tools\$btVersao"
$androidJar = Join-Path $sdkDir "platforms\android-33\android.jar"
if (-not (Test-Path $btDir) -or -not (Test-Path $androidJar)) { throw "Faltam pacotes. Rode: sdkmanager ""platforms;android-33"" ""build-tools;$btVersao""" }

$aapt2 = Join-Path $btDir "aapt2.exe"
$d8 = Join-Path $btDir "d8.bat"
$zipalign = Join-Path $btDir "zipalign.exe"
$apksigner = Join-Path $btDir "apksigner.bat"
$javac = Join-Path $jdkDir "bin\javac.exe"
$keytool = Join-Path $jdkDir "bin\keytool.exe"

if ($OutApk -eq "") { $OutApk = $saida }

if (Test-Path $buildDir) { Remove-Item -Recurse -Force $buildDir }
New-Item -ItemType Directory -Force -Path "$buildDir\gen", "$buildDir\classes", "$buildDir\dex" | Out-Null

$env:JAVA_HOME = $jdkDir
$env:PATH = "$jdkDir\bin;$env:PATH"

Write-Host "[1/5] aapt2 compile..." -ForegroundColor Cyan
& $aapt2 compile --dir "$projDir\res" -o "$buildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/5] aapt2 link..." -ForegroundColor Cyan
& $aapt2 link `
    -I $androidJar `
    --manifest "$projDir\AndroidManifest.xml" `
    --java "$buildDir\gen" `
    -o "$buildDir\unsigned.apk" `
    --auto-add-overlay `
    "$buildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/5] javac (--release 11)..." -ForegroundColor Cyan
$srcFiles = @(Get-ChildItem "$projDir\src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
if ($Porta -ne 5555) {
    New-Item -ItemType Directory -Force -Path "$buildDir\teste" | Out-Null
    $orig = $srcFiles | Where-Object { $_ -like "*\AdbLocal.java" }
    $novo = [IO.File]::ReadAllText($orig).Replace("PORTA = 5555", "PORTA = $Porta")
    [IO.File]::WriteAllText("$buildDir\teste\AdbLocal.java", $novo)
    $srcFiles = @($srcFiles | Where-Object { $_ -ne $orig }) + "$buildDir\teste\AdbLocal.java"
}
$srcFiles += @(Get-ChildItem "$buildDir\gen" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
# stubs\ = assinaturas ocultas do Android 13, 14 e 15 usadas pelo motor (wm\ModWm); compilam mas NAO entram no APK
New-Item -ItemType Directory -Force -Path "$buildDir\stubs" | Out-Null
$stubFiles = @(Get-ChildItem "$projDir\stubs" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
& $javac --release 11 -nowarn -encoding UTF-8 -cp $androidJar -d "$buildDir\stubs" @stubFiles
if ($LASTEXITCODE -ne 0) { throw "javac stubs failed" }
& $javac --release 11 -encoding UTF-8 -cp "$buildDir\stubs;$androidJar" -d "$buildDir\classes" @srcFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

$javaExe = Join-Path $jdkDir "bin\java.exe"
$d8Jar = Join-Path $btDir "lib\d8.jar"
$apksignerJar = Join-Path $btDir "lib\apksigner.jar"

Write-Host "[4/5] d8 dex..." -ForegroundColor Cyan
$classFiles = @(Get-ChildItem "$buildDir\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& $javaExe -cp $d8Jar com.android.tools.r8.D8 --min-api 26 --lib $androidJar --output "$buildDir\dex" @classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

# Add classes.dex to unsigned.apk using Python zipfile (reliable on Windows!)
python -c "
import zipfile
with zipfile.ZipFile(r'$buildDir\unsigned.apk', 'a') as z:
    z.write(r'$buildDir\dex\classes.dex', 'classes.dex', compress_type=zipfile.ZIP_DEFLATED)
"
if ($LASTEXITCODE -ne 0) { throw "zip classes.dex failed" }

Write-Host "[5/5] zipalign + apksigner..." -ForegroundColor Cyan
& $zipalign -f -p 4 "$buildDir\unsigned.apk" "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

# o Android so aceita atualizar um app assinado com a mesma chave: guarde os dois arquivos e nunca os publique
if (-not (Test-Path $keystore)) {
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $keystore) | Out-Null
    $by = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($by)
    [IO.File]::WriteAllText($senhaArq, ([BitConverter]::ToString($by) -replace "-", ""))
    & $keytool -genkeypair -keystore $keystore -storepass:file $senhaArq -alias mod -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=MOD Mizin"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

$outParent = Split-Path -Parent $OutApk
if (-not (Test-Path $outParent)) { New-Item -ItemType Directory -Force -Path $outParent | Out-Null }
& $javaExe -jar $apksignerJar sign --ks $keystore --ks-pass "file:$senhaArq" --out $OutApk "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& $javaExe -jar $apksignerJar verify --verbose $OutApk | Select-Object -First 6
$sz = (Get-Item $OutApk).Length
Write-Host "`n[OK] Built $OutApk ($sz bytes / $([math]::Round($sz/1024,1)) KB)" -ForegroundColor Green
