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
New-Item -ItemType Directory -Force out/classes,out/dex | Out-Null
. ./vendor/runtime.ps1
& "$bt\aapt2.exe" link -A app/src/main/assets -I $android --manifest app/src/main/AndroidManifest.xml -o out/base.apk --min-sdk-version 34 --target-sdk-version 35 --version-code 1 --version-name 0.1
javac -encoding UTF-8 -source 17 -target 17 -classpath "$android;$($deps -join ';')" -d out/classes (Get-ChildItem app/src/main/java -Recurse -Filter *.java).FullName
jar cf out/code.jar -C out/classes .
java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 34 --lib $android --output out/dex out/code.jar @deps
jar uf out/base.apk -C out/dex classes.dex -C out lib
& "$bt\zipalign.exe" -f -P 16 4 out/base.apk out/aligned.apk
if(!(Test-Path out/debug.jks)){keytool -genkeypair -keystore out/debug.jks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -validity 10000 -dname "CN=Android Debug"}
java -jar "$bt\lib\apksigner.jar" sign --ks out/debug.jks --ks-pass pass:android --out out/AD-Phone.apk out/aligned.apk
java -jar "$bt\lib\apksigner.jar" verify --verbose out/AD-Phone.apk
