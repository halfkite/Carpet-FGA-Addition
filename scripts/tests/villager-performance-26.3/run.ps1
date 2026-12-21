param(
    [Parameter(Mandatory)][string]$ServerFixture,
    [Parameter(Mandatory)][string]$FgaJar,
    [Parameter(Mandatory)][string]$JavaHome,
    [switch]$Smoke,
    [switch]$RemovedSite,
    [string]$LithiumJar
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path "$PSScriptRoot\..\..\..").Path
$fixture=(Resolve-Path -LiteralPath $ServerFixture).Path
$jdk=Join-Path (Resolve-Path -LiteralPath $JavaHome).Path 'bin'
$fga=(Resolve-Path -LiteralPath $FgaJar).Path
$run=Join-Path $root ('build\villager-26.3-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path $run,"$run\mods","$run\classes","$run\deps" | Out-Null
Write-Output "RUN=$run"
foreach ($file in 'server.jar','fabric-server-launch.jar','eula.txt','libraries','versions') {
    Copy-Item -LiteralPath "$fixture\$file" -Destination $run -Recurse
}
foreach ($pattern in 'fabric-api*.jar','carpet-349239-*.jar') {
    $file=@(Get-ChildItem "$fixture\mods\$pattern")
    if ($file.Count -ne 1) {throw "Expected exactly one $pattern"}
    Copy-Item $file[0].FullName "$run\mods"
}
Copy-Item $fga "$run\mods\fga.jar"
if ($LithiumJar) {Copy-Item -LiteralPath $LithiumJar "$run\mods\lithium.jar"}
$api=[IO.Compression.ZipFile]::OpenRead((Get-Item "$run\mods\fabric-api*.jar").FullName)
try {
    foreach ($entry in $api.Entries) {
        if ($entry.FullName -like 'META-INF/jars/*.jar') {
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,(Join-Path "$run\deps" $entry.Name))
        }
    }
} finally { $api.Dispose() }
$jars=@(Get-ChildItem "$run\libraries","$run\mods","$run\deps" -Recurse -Filter '*.jar' | ForEach-Object FullName)
$jars+="$run\versions\26.3\server-26.3.jar"
$class=if ($Smoke -or $RemovedSite) {'WorkstationProbe'} else {'VillagerProbe'}
& "$jdk\javac.exe" -encoding UTF-8 -cp ($jars -join ';') -d "$run\classes" "$PSScriptRoot\$class.java"
if ($LASTEXITCODE -ne 0) {throw 'Probe compilation failed'}
@{schemaVersion=1;id='fga_villager_probe';version='1';environment='server';entrypoints=@{main=@("carpet.fga.probe.$class")};depends=@{minecraft='26.3';'carpet-fga-addition'='*'}} | ConvertTo-Json -Depth 5 | Set-Content "$run\classes\fabric.mod.json" -Encoding utf8
& "$jdk\jar.exe" --create --file "$run\mods\probe.jar" -C "$run\classes" .
if ($LASTEXITCODE -ne 0) {throw 'Probe packaging failed'}
Set-Content "$run\server.properties" -Encoding ascii -Value @('online-mode=false','server-ip=127.0.0.1','server-port=0','view-distance=3','simulation-distance=3','level-seed=403263','level-type=minecraft:flat','generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1}]}','generate-structures=false','spawn-protection=0','pause-when-empty-seconds=0')
$proc=Start-Process "$jdk\java.exe" -ArgumentList @('-Xms2G','-Xmx2G','-XX:+UseG1GC',"-Dfga.removedSite=$($RemovedSite.IsPresent)",'-Dfga.disposableVillagerTest=true','-jar','fabric-server-launch.jar','nogui') -WorkingDirectory $run -WindowStyle Hidden -PassThru -RedirectStandardOutput "$run\stdout.log" -RedirectStandardError "$run\stderr.log"
$passed=$false
try {
    if (!$proc.WaitForExit(420000)) {throw 'Probe timeout'}
    $log=Get-Content "$run\stdout.log" -Raw
    $passed=$proc.ExitCode -eq 0 -and $log.Contains('VILLAGER_COMPLETE') -and -not $log.Contains('VILLAGER_ERROR')
    Select-String "$run\stdout.log" -Pattern 'VILLAGER_(RESULT|ERROR|COMPLETE|CHECK)' | ForEach-Object Line
    if (!$passed) {throw "See $run\stdout.log and stderr.log"}
} finally {
    if (!$proc.HasExited) {Stop-Process -Id $proc.Id -Force}
    @{minecraft='26.3';passed=$passed;fgaJar=$fga;sha256=(Get-FileHash $fga).Hash;probe=$class;removedSite=$RemovedSite.IsPresent;lithium=$LithiumJar} | ConvertTo-Json | Set-Content "$run\summary.json" -Encoding utf8
}
