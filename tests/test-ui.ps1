# PowerShell 7 + JDK 17. Supply -DependencyDir with an existing Maven
# copy-dependencies directory to run without network access or Maven.
param(
    [string]$DependencyDir,
    [string]$Platform = "$env:ANDROID_HOME\platforms\android-35\android.jar"
)
$ErrorActionPreference='Stop'
$Platform=(Resolve-Path -LiteralPath $Platform).Path
if($DependencyDir){$DependencyDir=(Resolve-Path -LiteralPath $DependencyDir).Path}
Set-Location (Split-Path $PSScriptRoot -Parent)
$manifest="$pwd\app\src\main\AndroidManifest.xml"
$version=([xml](Get-Content -Raw -LiteralPath $manifest)).manifest.GetAttribute('versionName','http://schemas.android.com/apk/res/android')
if($version -notmatch '^[0-9A-Za-z][0-9A-Za-z._+-]*$'){throw 'Invalid or missing android:versionName'}
$apk="$pwd\build\Jiangdu-$version.apk"
foreach($file in @($apk,'build/app.jar','build/webkit/classes.jar')){
    if(!(Test-Path -LiteralPath $file -PathType Leaf)){throw "Missing $file. Run build.ps1 first."}
}
$path=Join-Path "$pwd\validation" ('run-'+[guid]::NewGuid().ToString('N'))
$classes="$path\classes"
$extracted="$path\aar"
New-Item -ItemType Directory -Path "$classes\com\android\tools",$extracted -Force | Out-Null
if($DependencyDir){
    $lib=$DependencyDir
} else {
    $lib="$pwd\validation\lib"
    New-Item -ItemType Directory -Path $lib -Force | Out-Null
    mvn.cmd -B -ntp -f tests/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies "-DoutputDirectory=$lib"
    if($LASTEXITCODE -ne 0){throw 'Dependency download failed'}
}
# Treat the caller's dependency cache as read-only.
foreach($aar in Get-ChildItem -LiteralPath $lib -Filter *.aar -File){
    $archive=[System.IO.Compression.ZipFile]::OpenRead($aar.FullName)
    try {
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('classes.jar'),"$extracted\$($aar.BaseName).jar")
    } finally {$archive.Dispose()}
}
Set-Content -Encoding utf8 -Path "$classes\com\android\tools\test_config.properties" -Value @(
    "android_resource_apk=$apk".Replace('\','/')
    "android_merged_manifest=$manifest".Replace('\','/')
    'android_custom_package=net.jiangdu.sgs'
)
$cp="build/app.jar;$classes;$extracted/*;$lib/*;build/webkit/classes.jar"
javac.exe -encoding UTF-8 -cp "$Platform;$cp" -d $classes tests/UiTest.java tests/AccountBookTest.java tests/NetworkWatchTest.java
if($LASTEXITCODE -ne 0){throw 'Compilation failed'}
java.exe '-Dfile.encoding=UTF-8' '-Drobolectric.offline=true' "-Drobolectric.dependency.dir=$lib" '-Djava.awt.headless=true' -cp $cp org.junit.runner.JUnitCore net.jiangdu.sgs.UiTest net.jiangdu.sgs.AccountBookTest net.jiangdu.sgs.NetworkWatchTest
if($LASTEXITCODE -ne 0){throw 'Tests failed'}
