param([Parameter(Mandatory=$true)][string]$PersianWav)
# Uses pre-recorded 16 kHz mono PCM16 RIFF, containing the word خورشید.
# Compiles a separate test entry point. Production always uses WinMM.
$ErrorActionPreference='Stop'
$env:SAMPLE=(Resolve-Path -LiteralPath $PersianWav).Path
$folder=[IO.Path]::GetFullPath("$PSScriptRoot/../work/windows")
$dir=[IO.Path]::GetFullPath("$PSScriptRoot/../work/windows/setup-013/files")
[IO.Directory]::CreateDirectory($folder)|Out-Null
(Get-Content "$PSScriptRoot/Speech.cs" -Raw).Split('sealed class Mic:')[0]|Set-Content "$folder/Engine.cs" -Encoding utf8BOM
$fw="$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319"
& "$fw\csc.exe" /nologo /target:exe /platform:x64 /main:Integration /optimize+ /r:System.Web.Extensions.dll "/r:$fw\WPF\UIAutomationClient.dll" "/r:$fw\WPF\UIAutomationTypes.dll" "/r:$fw\WPF\WindowsBase.dll" "/out:$dir\Integration.exe" "$PSScriptRoot\installer\ShellLink.cs" "$PSScriptRoot\..\release\MahaKey-Windows\Widget.g.cs" "$folder\Engine.cs" "$PSScriptRoot\tests\Integration.cs"
if($LASTEXITCODE){throw 'Test build failed'}
try{& "$dir\Integration.exe";if($LASTEXITCODE){throw 'UI test failed'}}finally{Move-Item -LiteralPath "$dir\Integration.exe" -Destination "$folder/Integration.exe" -Force}
