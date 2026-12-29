param([switch]$DeviceChecks,[switch]$Release,[string]$AppLabel='AD Phone')
if($DeviceChecks -and $Release){throw 'Device checks use a separate debug package'}
if($Release -and (!$env:AD_KEYSTORE -or !$env:AD_ALIAS -or !$env:AD_STORE_PASS -or !$env:AD_KEY_PASS)){
 throw 'Set AD_KEYSTORE, AD_ALIAS, AD_STORE_PASS and AD_KEY_PASS for a release build'
}
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
if(!$env:ANDROID_HOME){$env:ANDROID_HOME="$env:USERPROFILE\AppData\Local\Android\Sdk"}
$bt="$env:ANDROID_HOME\build-tools\36.0.0"
$android="$env:ANDROID_HOME\platforms\android-36\android.jar"
if(!$env:JAVA_HOME){$env:JAVA_HOME=(Get-ChildItem 'C:\Program Files\Java\jdk-*' | Sort-Object Name -Descending | Select-Object -First 1).FullName}
$env:Path="$env:JAVA_HOME\bin;$env:Path"
cargo test --locked
cargo ndk -t arm64-v8a --platform 34 -o out/lib build --release --locked
$dest=if($Release){'out/release'}else{'out'}
$fixtures=@()
$manifest='app/src/main/AndroidManifest.xml'
$sources=(Get-ChildItem app/src/main/java -Recurse -Filter *.java).FullName
if($DeviceChecks){
 if(Test-Path 'out/fixtures/astronaut.png'){$fixtures=@('-A','out/fixtures')}
 $dest='out/device'
 $manifest='tests/AndroidManifest.xml'
 $sources+='tests/DeviceChecks.java'
}
New-Item -ItemType Directory -Force "$dest/classes","$dest/dex" | Out-Null
. ./vendor/runtime.ps1
& "$bt\aapt2.exe" compile --dir app/src/main/res -o "$dest/resources.zip"
& "$bt\aapt2.exe" link "$dest/resources.zip" -0 tflite -A app/src/main/assets @fixtures -I $android --manifest $manifest -o "$dest/base.apk" --min-sdk-version 34 --target-sdk-version 35 --version-code 2 --version-name 0.2.0
if($AppLabel -ne 'AD Phone'){
 $labelXml="$dest/app-label.xml"
 Set-Content -LiteralPath $labelXml -Value "<manifest package=`"dev.ad.phone`" xmlns:android=`"http://schemas.android.com/apk/res/android`"><application android:label=`"$([System.Security.SecurityElement]::Escape($AppLabel))`"/></manifest>" -Encoding utf8
 & "$bt\aapt2.exe" link "$dest/resources.zip" -0 tflite -A app/src/main/assets @fixtures -I $android --manifest $labelXml -o "$dest/labeled.apk" --min-sdk-version 34 --target-sdk-version 35 --version-code 2 --version-name 0.2.0
 Move-Item -LiteralPath "$dest/labeled.apk" -Destination "$dest/base.apk" -Force
}
javac -encoding UTF-8 -source 17 -target 17 -classpath "$android;$($deps -join ';')" -d "$dest/classes" @sources
jar cf "$dest/code.jar" -C "$dest/classes" .
java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 34 --lib $android --output "$dest/dex" "$dest/code.jar" @deps
jar uf "$dest/base.apk" -C "$dest/dex" classes.dex -C out lib
& "$bt\zipalign.exe" -f -P 16 4 "$dest/base.apk" "$dest/aligned.apk"
if($Release){
 $signing=@('--ks',$env:AD_KEYSTORE,'--ks-key-alias',$env:AD_ALIAS,'--ks-pass','env:AD_STORE_PASS','--key-pass','env:AD_KEY_PASS')
}else{
 if(!(Test-Path out/debug.jks)){keytool -genkeypair -keystore out/debug.jks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -validity 10000 -dname "CN=Android Debug"}
 $signing=@('--ks','out/debug.jks','--ks-pass','pass:android')
}
java -jar "$bt\lib\apksigner.jar" sign @signing --out "$dest/AD-Phone.apk" "$dest/aligned.apk"
java -jar "$bt\lib\apksigner.jar" verify --verbose "$dest/AD-Phone.apk"
