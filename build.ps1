param([switch]$Debug)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$home2 = Split-Path $root -Parent
$sdk = Join-Path $home2 'sdk'
$jdkDir = Get-ChildItem (Join-Path $home2 'jdk') -Directory | Select-Object -First 1
$env:JAVA_HOME = $jdkDir.FullName
$jbin = Join-Path $jdkDir.FullName 'bin'
$javac = Join-Path $jbin 'javac.exe'
$jar = Join-Path $jbin 'jar.exe'
$keytool = Join-Path $jbin 'keytool.exe'
$bt = Join-Path $sdk 'build-tools\35.0.0'
$aapt2 = Join-Path $bt 'aapt2.exe'
$d8 = Join-Path $bt 'd8.bat'
$zipalign = Join-Path $bt 'zipalign.exe'
$apksigner = Join-Path $bt 'apksigner.bat'
$androidJar = Join-Path $sdk 'platforms\android-35\android.jar'
$out = Join-Path $root 'build'

if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path (Join-Path $out 'classes'), (Join-Path $out 'gen'), (Join-Path $out 'dex') | Out-Null

Write-Host '[1/6] aapt2 compile ...'
& $aapt2 compile --dir (Join-Path $root 'res') -o (Join-Path $out 'res.zip')
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '[2/6] aapt2 link ...'
$linkArgs = @('-o', (Join-Path $out 'base.apk'), '-I', $androidJar,
    '--manifest', (Join-Path $root 'AndroidManifest.xml'),
    '--java', (Join-Path $out 'gen'), (Join-Path $out 'res.zip'))
if ($Debug) { $linkArgs = @('--debug-mode') + $linkArgs }
& $aapt2 link @linkArgs
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '[3/6] javac ...'
$srcs = @()
$srcs += Get-ChildItem (Join-Path $root 'src') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$srcs += Get-ChildItem (Join-Path $out 'gen') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -source 8 -target 8 -classpath $androidJar -d (Join-Path $out 'classes') $srcs
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '[4/6] d8 dex ...'
Push-Location (Join-Path $out 'classes')
& $jar cf (Join-Path $out 'app.jar') .
Pop-Location
& $d8 --release --lib $androidJar --output (Join-Path $out 'dex') (Join-Path $out 'app.jar')
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }
Push-Location (Join-Path $out 'dex')
& $jar uf (Join-Path $out 'base.apk') classes.dex
Pop-Location

Write-Host '[5/6] zipalign ...'
& $zipalign -f 4 (Join-Path $out 'base.apk') (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '[6/6] apksigner ...'
$ksDir = Join-Path $root 'keystore'
if (-not (Test-Path $ksDir)) { New-Item -ItemType Directory -Force -Path $ksDir | Out-Null }
$ks = Join-Path $ksDir 'my.keystore'
if (-not (Test-Path $ks)) {
  $prev = $ErrorActionPreference
  $ErrorActionPreference = 'SilentlyContinue'
  & $keytool -genkeypair -keystore $ks -alias miao -keyalg RSA -keysize 2048 `
      -validity 10000 -storepass miaomiao123 -keypass miaomiao123 `
      -dname 'CN=Miao,O=Miao,C=CN'
  $ErrorActionPreference = $prev
}
& $apksigner sign --ks $ks --ks-pass pass:miaomiao123 --key-pass pass:miaomiao123 `
    --out (Join-Path $out 'xiaoheihe-auto.apk') (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }
& $apksigner verify (Join-Path $out 'xiaoheihe-auto.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }

$apk = Join-Path $out 'xiaoheihe-auto.apk'
Write-Host "DONE: $apk"
Write-Host ("SIZE: " + (Get-Item $apk).Length + " bytes")