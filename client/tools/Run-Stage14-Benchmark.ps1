param([string]$ProjectRoot='D:\TwinFront',[switch]$Smoke,[switch]$Live)
$ErrorActionPreference='Stop'
if($Smoke -and $Live){throw 'Choose -Smoke or -Live, not both.'}
$ProjectRoot=(Resolve-Path -LiteralPath $ProjectRoot).Path
if(!(Test-Path (Join-Path $ProjectRoot 'client\pom.xml'))){throw 'Project not found.'}
$mode=if($Live){'live'}elseif($Smoke){'smoke'}else{'fixture'}
$dir=Join-Path $ProjectRoot ("evidence\stage14\"+$mode+"-"+(Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path $dir -Force | Out-Null
$hardware=Join-Path $dir 'hardware.txt'
Push-Location $ProjectRoot
$oldMode=$env:LOK_RENDER_BENCHMARK
$oldOutput=$env:LOK_BENCHMARK_OUTPUT
$oldDev=$env:LOK_ALLOW_DEVELOPMENT_ASSETS
try{
    "Test mode: $mode" | Set-Content -LiteralPath $hardware -Encoding UTF8
    "Benchmark profile: Stage14 renderer plus production minimap; live mode uses normal multiplayer UI." | Add-Content -LiteralPath $hardware
    "Start: $(Get-Date -Format o)" | Add-Content -LiteralPath $hardware
    "Git HEAD: $(& git rev-parse HEAD)" | Add-Content -LiteralPath $hardware
    "Git status:" | Add-Content -LiteralPath $hardware
    & git status --short -- client shared server pom.xml | Add-Content -LiteralPath $hardware
    $version=(Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
    if($version -notmatch '^LOK-ASSET-[0-9a-f]{64}$'){throw 'OFFICIAL asset manifest required.'}
    "Asset manifest: $version" | Add-Content -LiteralPath $hardware
    Get-ChildItem .\shared\src\main\resources -Recurse -File | Where-Object { $_.Extension -eq '.json' } | Get-FileHash -Algorithm SHA256 | Format-List | Out-String | Add-Content -LiteralPath $hardware
    try {
        Get-CimInstance Win32_OperatingSystem | Select-Object Caption,Version,OSArchitecture,TotalVisibleMemorySize | Format-List | Out-String | Add-Content -LiteralPath $hardware
        Get-CimInstance Win32_Processor | Select-Object Name,NumberOfCores,NumberOfLogicalProcessors | Format-List | Out-String | Add-Content -LiteralPath $hardware
        Get-CimInstance Win32_VideoController | Select-Object Name,DriverVersion,AdapterRAM,CurrentHorizontalResolution,CurrentVerticalResolution,CurrentRefreshRate | Format-List | Out-String | Add-Content -LiteralPath $hardware
    } catch { "Hardware query incomplete: $($_.Exception.Message)" | Add-Content -LiteralPath $hardware }
    "Java:" | Add-Content -LiteralPath $hardware
    cmd /c 'java -version 2>&1' | Add-Content -LiteralPath $hardware
    Remove-Item Env:LOK_ALLOW_DEVELOPMENT_ASSETS -ErrorAction SilentlyContinue
    if($Live){Remove-Item Env:LOK_RENDER_BENCHMARK -ErrorAction SilentlyContinue}
    else{$env:LOK_RENDER_BENCHMARK=if($Smoke){'smoke'}else{'1'}}
    $env:LOK_BENCHMARK_OUTPUT=$dir
    Write-Host "Evidence directory: $dir"
    if(!$Live){Write-Host 'Keep the benchmark window visible and unminimized. Close after the final result appears.'}
    else{Write-Host 'Normal client: enter a real match, F3 for FPS, F8 to record when both sides have 200 ground units.'}
    & mvn -pl client javafx:run | Tee-Object -FilePath (Join-Path $dir 'client-console.txt')
    $result=$LASTEXITCODE
    if($result -ne 0){throw "Maven/client exit code $result"}
    Write-Host "Reports: $dir"
    Get-ChildItem -LiteralPath $dir -Recurse -Filter summary.json | ForEach-Object {Get-Content -LiteralPath $_.FullName}
}
finally{
    $env:LOK_RENDER_BENCHMARK=$oldMode
    $env:LOK_BENCHMARK_OUTPUT=$oldOutput
    $env:LOK_ALLOW_DEVELOPMENT_ASSETS=$oldDev
    Pop-Location
}
