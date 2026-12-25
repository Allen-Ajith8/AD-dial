$deps=@()
foreach($module in 'tensorflow-lite','tensorflow-lite-api'){
 $zip=[IO.Compression.ZipFile]::OpenRead((Resolve-Path "vendor/$module.aar"))
 try{
  $jar="out/$module.jar"
  [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'),(Join-Path $PWD $jar),$true)
  $deps+=$jar
  if($module -eq 'tensorflow-lite'){
   [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('jni/arm64-v8a/libtensorflowlite_jni.so'),(Join-Path $PWD 'out/lib/arm64-v8a/libtensorflowlite_jni.so'),$true)
  }
 }finally{$zip.Dispose()}
}
