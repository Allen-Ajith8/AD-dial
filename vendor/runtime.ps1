$deps=@()
$version='1.4.2'
$hashes=@{
 'tensorflow-lite'='9B02CDF9DB0A698B341B59E75C54AB8221D6304577CC43830D01024CAF1FCA74'
 'tensorflow-lite-api'='66C2BA8086BD5CBF89BEC2BD81C3DE6C1A852312829CD55BC30C9DD26FFA357C'
}
$artifacts=@{
 'tensorflow-lite'='litert'
 'tensorflow-lite-api'='litert-api'
}
foreach($module in 'tensorflow-lite','tensorflow-lite-api'){
 $aar="vendor/$module.aar"
 if(!(Test-Path -LiteralPath $aar)){
  $download="out/$module-$version.aar"
  $artifact=$artifacts[$module]
  Invoke-WebRequest "https://dl.google.com/dl/android/maven2/com/google/ai/edge/litert/$artifact/$version/$artifact-$version.aar" -OutFile $download
  if((Get-FileHash $download).Hash -ne $hashes[$module]){throw "Invalid download for $module"}
  Move-Item -LiteralPath $download -Destination $aar
 }
 if((Get-FileHash $aar).Hash -ne $hashes[$module]){throw "Unexpected checksum for $aar. Expected LiteRT $version."}
 $zip=[IO.Compression.ZipFile]::OpenRead((Resolve-Path $aar))
 try{
  $jar="out/$module.jar"
  [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'),(Join-Path $PWD $jar),$true)
  $deps+=$jar
  if($module -eq 'tensorflow-lite'){
   [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('jni/arm64-v8a/libtensorflowlite_jni.so'),(Join-Path $PWD 'out/lib/arm64-v8a/libtensorflowlite_jni.so'),$true)
  }
 }finally{$zip.Dispose()}
}
