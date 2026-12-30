param(
    [Parameter(Mandatory=$true)][ValidateSet('Server','Player1','Player2','Verify')][string]$Role,
    [Parameter(Mandatory=$true)][ValidatePattern('^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$')][string]$RunId,
    [string]$ProjectRoot='D:\TwinFront'
)
$ErrorActionPreference='Stop'
$ProjectRoot=(Resolve-Path -LiteralPath $ProjectRoot).Path
$dir=Join-Path $ProjectRoot ("evidence\stage16\"+$RunId)
Push-Location $ProjectRoot
try {
    if ($Role -eq 'Verify') {
        $reports=@()
        foreach($name in @('Player1','Player2')){
            $roleDir=Join-Path $dir $name
            $files=@(Get-ChildItem -LiteralPath $roleDir -Recurse -Filter summary.json -File)
            if($files.Count -ne 1){throw "Expected exactly one summary for $name; do not silently select a successful retry."}
            $report=Get-Content -LiteralPath $files[0].FullName -Raw | ConvertFrom-Json
            $slot=if($name -eq 'Player1'){1}else{2}
            if($report.mode -ne 'CONTROLLED_TCP_FIXTURE' -or $report.result -ne 'PASS_CONTROLLED_TCP_CLIENT' -or
                $report.ownSlot -ne $slot -or $report.roomId -notmatch '^[1-9][0-9]{5}$' -or
                $report.durationSeconds -ne 600 -or $report.meanFps -lt 30 -or
                $report.minPlayer1Ground -ne 200 -or $report.maxPlayer1Ground -ne 200 -or
                $report.minPlayer2Ground -ne 200 -or $report.maxPlayer2Ground -ne 200 -or
                $report.minPlayer1GroundCommanders -ne 1 -or $report.minPlayer2GroundCommanders -ne 1 -or
                $report.observedTickRateHz -lt 19 -or $report.observedTickRateHz -gt 21 -or
                $report.observedSnapshotRateHz -lt 9.5 -or $report.observedSnapshotRateHz -gt 10.5){
                throw "$name did not pass the controlled 600-second acceptance criteria."
            }
            $reports+=$report
        }
        if($reports[0].roomId -ne $reports[1].roomId){throw 'Players measured different rooms.'}
        $overlap=[Math]::Min($reports[0].lastAppliedTick,$reports[1].lastAppliedTick)-[Math]::Max($reports[0].firstAppliedTick,$reports[1].firstAppliedTick)
        if($overlap -lt 11400){throw 'Measurement windows must overlap by at least 570 simulated seconds.'}
        $serverLog=Join-Path $dir 'Server\console.txt'
        if(!(Test-Path -LiteralPath $serverLog)){throw 'Missing controlled server log.'}
        if(!(Select-String -LiteralPath $serverLog -Pattern ("STAGE16 CONTROLLED fixture prepared: room="+$reports[0].roomId+" tick=16160 units=400") -Quiet)){
            throw 'No matching controlled preparation in server log.'
        }
        $pair=[ordered]@{
            result='PASS_CONTROLLED_TCP_PAIR'
            scope='Two JavaFX clients and real TCP, controlled in-memory preparation; not official normal gameplay or cloud acceptance'
            roomId=$reports[0].roomId
            overlappingTicks=$overlap
            clients=@($reports | ForEach-Object { [ordered]@{
                slot=$_.ownSlot; meanFps=$_.meanFps; tickHz=$_.observedTickRateHz; snapshotHz=$_.observedSnapshotRateHz; frames=$_.frames
            }})
        }
        $pair | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $dir 'pair-summary.json') -Encoding UTF8
        $pair | ConvertTo-Json -Depth 5
        return
    }
    $roleDir=Join-Path $dir $Role
    if(Test-Path -LiteralPath $roleDir){throw "Role evidence already exists; use a new RunId rather than overwriting it."}
    if($Role -ne 'Server' -and !(Test-Path (Join-Path $dir 'Server\hardware.txt'))){throw 'Start the matching Server role first.'}
    New-Item -ItemType Directory -Path $roleDir -Force | Out-Null
    $manifest=(Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
    if($manifest -notmatch '^LOK-ASSET-[0-9a-f]{64}$'){throw 'Verified official asset manifest required.'}
    $hw=Join-Path $roleDir 'hardware.txt'
    @("Stage16 CONTROLLED TCP fixture; NOT release gameplay", "Role: $Role","RunId: $RunId","Start: $(Get-Date -Format o)","Git HEAD: $(& git rev-parse HEAD)","Manifest: $manifest") | Set-Content -LiteralPath $hw -Encoding UTF8
    & git diff --cached --stat | Add-Content -LiteralPath $hw
    & git status --short -- client server shared pom.xml | Add-Content -LiteralPath $hw
    try{
        Get-CimInstance Win32_OperatingSystem | Select-Object Caption,Version,TotalVisibleMemorySize | Format-List | Out-String | Add-Content -LiteralPath $hw
        Get-CimInstance Win32_Processor | Select-Object Name,NumberOfCores,NumberOfLogicalProcessors | Format-List | Out-String | Add-Content -LiteralPath $hw
        Get-CimInstance Win32_VideoController | Select-Object Name,DriverVersion,CurrentHorizontalResolution,CurrentVerticalResolution | Format-List | Out-String | Add-Content -LiteralPath $hw
    }catch{"Hardware query incomplete: $($_.Exception.Message)" | Add-Content -LiteralPath $hw}
    cmd /c 'java -version 2>&1' | Add-Content -LiteralPath $hw
    Remove-Item Env:LOK_ALLOW_DEVELOPMENT_ASSETS -ErrorAction SilentlyContinue
    Remove-Item Env:LOK_RENDER_BENCHMARK -ErrorAction SilentlyContinue
    if($Role -eq 'Server'){
        $jar=Join-Path $ProjectRoot 'server\target\twinfront-server-1.0.0-SNAPSHOT.jar'
        $test=Join-Path $ProjectRoot 'server\target\test-classes'
        if(!(Test-Path -LiteralPath $jar) -or !(Test-Path (Join-Path $test 'com\twinfront\server\Stage16PeakServer.class'))){
            throw 'Run mvn clean install first.'
        }
        $env:LOK_STAGE16_TEST_SERVER='1'
        $env:SERVER_ASSET_MANIFEST_VERSION=$manifest
        Write-Host 'CONTROLLED TCP TEST SERVER: 127.0.0.1:7788; never deploy.'
        & java -cp "$test;$jar" com.twinfront.server.Stage16PeakServer | Tee-Object -FilePath (Join-Path $roleDir 'console.txt')
    }else{
        $env:LOK_STAGE16_CONTROLLED='1'
        $env:LOK_BENCHMARK_OUTPUT=$roleDir
        Write-Host 'Connect to 127.0.0.1 port 7788; F8 on Ground 200 + 200. Keep both windows visible.'
        & mvn -pl client javafx:run | Tee-Object -FilePath (Join-Path $roleDir 'console.txt')
    }
    if($LASTEXITCODE -ne 0){throw "$Role exit code $LASTEXITCODE"}
} finally {
    Remove-Item Env:LOK_STAGE16_TEST_SERVER,Env:LOK_STAGE16_CONTROLLED,Env:LOK_BENCHMARK_OUTPUT -ErrorAction SilentlyContinue
    Pop-Location
}
