param([switch]$ReuseWidget)
$ErrorActionPreference='Stop'
$win=Split-Path $PSScriptRoot
$project=Split-Path $win
$release=Join-Path $project 'release'
$app=Join-Path $release 'MahaKey-Windows'
$build=Join-Path $project 'work\windows\setup-013'
$files=Join-Path $build 'files'
New-Item -ItemType Directory -Path "$files\models" -Force |Out-Null
$fw="$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319"
$icon="$win\MahaKey.ico"
$names=@('tinyasr.dll','models/en-fa.tzf','models/fa.tzf','models/tinypar.tpar','models/silero_vad.onnx','LICENSE.txt','TinyASR-LICENSE.txt','Silero-LICENSE.txt','NOTICES.txt','Guide-FA.txt')
foreach($file in $names){
 $line=Get-Content "$app\SHA256SUMS.txt"|Where-Object {$_.EndsWith("  $file")}
 if(!$line -or (Get-FileHash "$app\$file").Hash -ne $line.Substring(0,64)){throw "Unexpected input $file"}
 Copy-Item -LiteralPath "$app\$file" -Destination "$files\$file" -Force
}
$notices=(Get-Content "$files\NOTICES.txt" -Raw -Encoding utf8).Replace("0.1.0","0.1.3")
Set-Content "$files\NOTICES.txt" $notices -Encoding utf8BOM
Copy-Item -LiteralPath "$PSScriptRoot\Guide-FA.txt" -Destination "$files\Guide-FA.txt" -Force
Set-Content "$build\Version.cs" '[assembly:System.Reflection.AssemblyVersion("0.1.3.0")][assembly:System.Reflection.AssemblyProduct("MahaKey")][assembly:System.Reflection.AssemblyCompany("MAHAMIR")]'
if(!$ReuseWidget){
& "$fw\csc.exe" /nologo /target:winexe /platform:x64 /optimize+ "/win32icon:$icon" /r:System.Web.Extensions.dll "/r:$fw\WPF\UIAutomationClient.dll" "/r:$fw\WPF\UIAutomationTypes.dll" "/r:$fw\WPF\WindowsBase.dll" "/out:$files\MahaKey.exe" "$PSScriptRoot\ShellLink.cs" "$app\Widget.g.cs" "$win\Speech.cs" "$build\Version.cs"
if($LASTEXITCODE){throw 'Widget build failed'}
}elseif(!(Test-Path "$files\MahaKey.exe")){throw "Previously built widget missing"}
$names+='MahaKey.exe'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive="$build\Payload.zip"
$stream=[IO.File]::Open($archive,'Create','ReadWrite','None')
try{
 $zip=[IO.Compression.ZipArchive]::new($stream,'Create')
 $entries=foreach($file in $names){
   $p=Join-Path $files $file
   [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$p,$file,[IO.Compression.CompressionLevel]::Optimal)|Out-Null
   '{"'+$file+'","'+(Get-FileHash $p).Hash.ToLowerInvariant()+'"}'
 }
}finally{if($zip){$zip.Dispose()};$stream.Dispose()}
$source='using System.Collections.Generic; static class Contents {internal const string Archive="'+(Get-FileHash $archive).Hash.ToLowerInvariant()+'"; internal static readonly Dictionary<string,string> Files=new Dictionary<string,string>{'+($entries -join ',')+'};}'
Set-Content -LiteralPath "$build\Contents.cs" -Value $source -Encoding utf8BOM
$setup="$release\MahaKey-Setup-0.1.3-x64.exe"
& "$fw\csc.exe" /nologo /target:winexe /platform:x64 /optimize+ "/win32icon:$icon" "/resource:$archive,MahaKey.payload" /r:System.IO.Compression.dll "/out:$setup" "$PSScriptRoot\Setup.cs" "$PSScriptRoot\ShellLink.cs" "$build\Contents.cs"
if($LASTEXITCODE){throw 'Installer build failed'}
Get-Item $setup |Select-Object Name,Length
Get-FileHash $setup |Select-Object Hash
