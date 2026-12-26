$deps=@()
$version='2.16.1'
$hashes=@{
 'tensorflow-lite'='34B065817E294E7DD3569504E8B9454938CEAE453B6A459DA54D5F6E45D3C94E'
 'tensorflow-lite-api'='885B95BC9E47A4AA5CF8E71523AED9B05E397CFEF1EA09773F13FEA8B649FCEE'
}
foreach($module in 'tensorflow-lite','tensorflow-lite-api'){
 $aar="vendor/$module.aar"
 if(!(Test-Path -LiteralPath $aar)){
  $download="out/$module-$version.aar"
  Invoke-WebRequest "https://repo.maven.apache.org/maven2/org/tensorflow/$module/$version/$module-$version.aar" -OutFile $download
  if((Get-FileHash $download).Hash -ne $hashes[$module]){throw "Invalid download for $module"}
  Move-Item -LiteralPath $download -Destination $aar
 }
 if((Get-FileHash $aar).Hash -ne $hashes[$module]){throw "Unexpected checksum for $aar. Expected TensorFlow Lite $version."}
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
