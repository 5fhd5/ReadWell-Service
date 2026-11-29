param(
    [int]$BookCount = 200,
    [int]$Iterations = 80,
    [int]$Concurrency = 8
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$benchmarkDirectory = Join-Path $root "build\benchmark"
$releaseJar = Join-Path $root "build\release\readwell-server-1.0.0-all.jar"
New-Item -ItemType Directory -Force -Path $benchmarkDirectory | Out-Null

Push-Location $root
try {
    & (Join-Path $root "gradlew.bat") releaseArtifacts --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Release artifact build failed."
    }
}
finally {
    Pop-Location
}

function Start-ReadWell([string]$Name, [int]$Port, [string]$Mode) {
    $database = Join-Path $benchmarkDirectory "$Name.db"
    Remove-Item -LiteralPath $database -Force -ErrorAction SilentlyContinue
    $arguments = @(
        "-jar",
        $releaseJar,
        "--host=127.0.0.1",
        "--port=$Port",
        "--db=$database",
        "--tag-loading=$Mode"
    )
    return Start-Process `
        -FilePath "java" `
        -ArgumentList $arguments `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $benchmarkDirectory "$Name.out.log") `
        -RedirectStandardError (Join-Path $benchmarkDirectory "$Name.err.log") `
        -PassThru
}

function Wait-Healthy([int]$Port) {
    for ($attempt = 1; $attempt -le 60; $attempt++) {
        try {
            $health = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/health" -TimeoutSec 2
            if ($health.status -eq "UP") {
                return
            }
        }
        catch {
            Start-Sleep -Milliseconds 250
        }
    }
    throw "Service on port $Port did not become healthy."
}

function Seed-Books([int]$Port, [int]$Count) {
    for ($index = 1; $index -le $Count; $index++) {
        $priority = @("LOW", "MEDIUM", "HIGH")[$index % 3]
        $body = @{
            title = "Benchmark Book {0:D4}" -f $index
            author = "Author {0:D2}" -f ($index % 20)
            publicationYear = 2000 + ($index % 20)
            totalPages = 200 + ($index % 300)
            priority = $priority
            tags = @("tag-$($index % 7)", "tag-$($index % 11)")
        } | ConvertTo-Json
        Invoke-RestMethod `
            -Uri "http://127.0.0.1:$Port/api/v1/books" `
            -Method Post `
            -ContentType "application/json" `
            -Body $body | Out-Null
    }
}

function Measure-Endpoint([int]$Port) {
    1..5 | ForEach-Object {
        Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/books" | Out-Null
    }
    $samples = 1..$Iterations | ForEach-Object -Parallel {
        $client = [System.Net.Http.HttpClient]::new()
        try {
            $watch = [System.Diagnostics.Stopwatch]::StartNew()
            $response = $client.GetAsync("http://127.0.0.1:$using:Port/api/v1/books").GetAwaiter().GetResult()
            $null = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
            $response.EnsureSuccessStatusCode() | Out-Null
            $watch.Elapsed.TotalMilliseconds
        }
        finally {
            $client.Dispose()
        }
    } -ThrottleLimit $Concurrency

    $sorted = $samples | Sort-Object
    [pscustomobject]@{
        samples = $sorted.Count
        meanMs = [math]::Round(($sorted | Measure-Object -Average).Average, 2)
        p50Ms = [math]::Round($sorted[[math]::Floor($sorted.Count * 0.50)], 2)
        p95Ms = [math]::Round($sorted[[math]::Floor($sorted.Count * 0.95) - 1], 2)
        maxMs = [math]::Round($sorted[-1], 2)
    }
}

$naive = $null
$batch = $null
try {
    $naive = Start-ReadWell "naive" 18081 "per-book"
    $batch = Start-ReadWell "batch" 18082 "batch"
    Wait-Healthy 18081
    Wait-Healthy 18082
    Seed-Books 18081 $BookCount
    Seed-Books 18082 $BookCount

    $naiveResult = Measure-Endpoint 18081
    $batchResult = Measure-Endpoint 18082
    $result = [pscustomobject]@{
        measuredAt = (Get-Date).ToString("o")
        bookCount = $BookCount
        iterations = $Iterations
        concurrency = $Concurrency
        perBookTagLoading = $naiveResult
        batchedTagLoading = $batchResult
        p95ReductionPercent = [math]::Round(
            100 * (1 - ($batchResult.p95Ms / $naiveResult.p95Ms)),
            2
        )
    }
    $result | ConvertTo-Json -Depth 5 |
        Set-Content -Path (Join-Path $benchmarkDirectory "results.json")
    $result | ConvertTo-Json -Depth 5
}
finally {
    if ($null -ne $naive -and -not $naive.HasExited) {
        Stop-Process -Id $naive.Id -Force
    }
    if ($null -ne $batch -and -not $batch.HasExited) {
        Stop-Process -Id $batch.Id -Force
    }
}

