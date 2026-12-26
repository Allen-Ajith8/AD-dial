param([string]$Serial)
$ErrorActionPreference='Stop'
$target=if($Serial){@('-s',$Serial)}else{@()}
$lines=adb @target logcat -d -s AdPhoneChecks
$start=($lines | Select-String 'PASS selected phone' | Select-Object -Last 1).LineNumber
if(!$start){throw "No device check results found"}
$run=$lines | Select-Object -Skip ($start-1)
if(($run -match 'FAIL') -or !($run -match 'ALL PASS')){throw "Device checks incomplete or failed"}
$verify=$run | Select-String 'VERIFY ringtone sound and usage in dumpsys notification for (ring-[a-f0-9-]+)'
if($verify){
 $id=$verify.Matches[0].Groups[1].Value
 $testPackage=$false
 $found=$false
 foreach($line in (adb @target shell dumpsys notification)){
  if($line -match 'AppSettings: (\S+)'){$testPackage=$matches[1] -eq 'dev.ad.phone.checks'}
  if($testPackage -and $line.Contains($id) -and $line.Contains('mSound=content://') -and
    $line.Contains('usage=USAGE_NOTIFICATION_RINGTONE') -and $line.Contains('mDeleted=false')){$found=$true}
 }
 if(!$found){throw 'Could not verify the registered ringtone channel'}
 Write-Output 'PASS ringtone URI and ringtone usage verified in system channel record'
}
Write-Output "PASS $(@($run -match 'PASS ').Count) on-device checks"
