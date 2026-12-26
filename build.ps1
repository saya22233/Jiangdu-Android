# PowerShell 7 + JDK 17 + Android SDK 35. Build without Gradle.
param(
    [string]$BuildTools = "$env:ANDROID_HOME\build-tools\35.0.0",
    [string]$Platform = "$env:ANDROID_HOME\platforms\android-35\android.jar",
    [string]$WebKit = "$PSScriptRoot\webkit.aar",
    [string]$Key = "$PSScriptRoot\local.p12"
)
$ErrorActionPreference='Stop'
if ([string]::IsNullOrWhiteSpace($env:JIANGDU_CHANNEL_PARAMETER)) {
    throw 'Set JIANGDU_CHANNEL_PARAMETER to an authorized client-side parameter. Do not include private credentials in an APK.'
}
if ($env:JIANGDU_CHANNEL_PARAMETER -notmatch '^[\x21-\x7e]{1,512}\z') {
    throw 'The channel parameter must contain only printable non-space ASCII characters.'
}
Set-Location $PSScriptRoot
function Invoke-BuildStep([string]$Program,[string[]]$Parameters) {
    & $Program @Parameters
    if($LASTEXITCODE -ne 0){throw "$Program failed, exit $LASTEXITCODE"}
}
$src="$PSScriptRoot\app\src\main"
$bin="$env:JAVA_HOME\bin"
$manifest="$src\AndroidManifest.xml"
$version=([xml](Get-Content -Raw -LiteralPath $manifest)).manifest.GetAttribute('versionName','http://schemas.android.com/apk/res/android')
if($version -notmatch '^[0-9A-Za-z][0-9A-Za-z._+-]*$'){throw 'Invalid or missing android:versionName'}
$out="$PSScriptRoot\build"
# Isolate all compiler inputs and intermediates, including generated R and DEX.
# Old builds remain available but cannot silently contribute deleted classes.
$build=Join-Path $out ('run-'+[guid]::NewGuid().ToString('N'))
$tools=(Resolve-Path -LiteralPath $BuildTools).Path
$lib=(Resolve-Path -LiteralPath $Platform).Path
if(!(Test-Path -LiteralPath $WebKit)){
    Invoke-WebRequest 'https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/1.10.0/webkit-1.10.0.aar' -OutFile $WebKit
}
if ((Get-FileHash -LiteralPath $WebKit).Hash -ne 'FDC05992036D0665090B77D7050F9BABCE74DCE95B5364C79026D1DF4DC46ABA') {throw 'Unexpected AndroidX WebKit AAR'}
New-Item -Force -Type Directory -Path "$build\gen","$build\java","$build\dex","$build\webkit" | Out-Null
# Only the local build directory contains this generated class. APKs are inspectable.
$clientParameter=$env:JIANGDU_CHANNEL_PARAMETER.Replace('\','\\').Replace('"','\"')
$config='package net.jiangdu.sgs; final class ChannelConfig { static final String SIGNING_SUFFIX = "' + $clientParameter + '"; }'
Set-Content -LiteralPath "$build\gen\ChannelConfig.java" -Value $config -Encoding utf8NoBOM
Invoke-BuildStep tar.exe @('-xf',$WebKit,'-C',"$build\webkit",'classes.jar')
$jar="$build\webkit\classes.jar"
Invoke-BuildStep "$tools\aapt2.exe" @('compile','--dir',"$src\res",'-o',"$build\res.zip")
Invoke-BuildStep "$tools\aapt2.exe" @('link','-I',$lib,'--manifest',$manifest,'--java',"$build\gen",'-A',"$src\assets",'-o',"$build\base.apk","$build\res.zip")
$files=(Get-ChildItem -LiteralPath "$src\java","$build\gen" -Recurse -Filter *.java -File | Sort-Object FullName).FullName
Invoke-BuildStep "$bin\javac.exe" (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-bootclasspath',"$lib;$tools\core-lambda-stubs.jar",'-classpath',$jar,'-d',"$build\java")+$files)
Invoke-BuildStep "$bin\jar.exe" @('cf',"$build\app.jar",'-C',"$build\java",'.')
Invoke-BuildStep "$bin\java.exe" @('-cp',"$tools\lib\d8.jar",'com.android.tools.r8.D8','--release','--min-api','26','--lib',$lib,'--output',"$build\dex","$build\app.jar",$jar)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[System.IO.Compression.ZipFile]::Open("$build\base.apk",'Update')
try{[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$build\dex\classes.dex",'classes.dex')|Out-Null} finally {$zip.Dispose()}
Invoke-BuildStep "$tools\zipalign.exe" @('-f','4',"$build\base.apk","$build\aligned.apk")
if(!$env:JIANGDU_STORE_PASSWORD){throw 'Provide JIANGDU_STORE_PASSWORD for your own signing key.'}
if(!(Test-Path -LiteralPath $Key)){
    Invoke-BuildStep "$bin\keytool.exe" @('-genkeypair','-alias','jiangdu','-keyalg','RSA','-keysize','3072','-validity','10000','-storetype','PKCS12','-keystore',$Key,'-storepass:env','JIANGDU_STORE_PASSWORD','-dname','CN=Jiangdu Personal Build')
}
$apk="$build\Jiangdu-$version.apk"
Invoke-BuildStep "$bin\java.exe" @('-jar',"$tools\lib\apksigner.jar",'sign','--ks',$Key,'--ks-pass','env:JIANGDU_STORE_PASSWORD','--ks-key-alias','jiangdu','--v4-signing-enabled','false','--out',$apk,"$build\aligned.apk")
Invoke-BuildStep "$bin\java.exe" @('-jar',"$tools\lib\apksigner.jar",'verify','--verbose','--print-certs',$apk)
Invoke-BuildStep "$tools\zipalign.exe" @('-c','4',$apk)
# Publish only after signature and alignment checks. The UI tests consume the
# fresh class archive, not the compatibility copy of the Java output tree.
Copy-Item -LiteralPath "$build\java","$build\webkit" -Destination $out -Recurse -Force
Copy-Item -LiteralPath "$build\app.jar",$apk -Destination $out -Force
Get-FileHash -LiteralPath "$out\Jiangdu-$version.apk" | Format-List Hash,Path
