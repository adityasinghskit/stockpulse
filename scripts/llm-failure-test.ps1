# End-to-end test of StockPulse's LLM failure handling, against scripts/fake-llm-gateway.mjs.
# Needs no real LLM key. Runs on Windows PowerShell 5.1 and PowerShell 7.
#
# 1. node scripts/fake-llm-gateway.mjs 9099
# 2. Start a backend pointed at it, with a short read timeout so the "slow" case finishes quickly.
#    Use a separate database so your demo data is untouched (create it first: CREATE DATABASE stockpulse_test):
#      $env:LLM_BASE_URL = "http://localhost:9099"; $env:LLM_API_KEY = "fake"
#      $env:DB_URL = "jdbc:postgresql://localhost:5432/stockpulse_test"
#      java -jar backend\target\stockpulse-backend-0.1.0.jar --server.port=8082 --llm.read-timeout=5s
# 3. .\scripts\llm-failure-test.ps1 -Api http://localhost:8082
param(
    [string]$Api = 'http://localhost:8082',
    [string]$Gateway = 'http://localhost:9099',
    [string]$ProductId = 'PRD-001'
)
$ErrorActionPreference = 'Stop'
$script:failures = 0
$script:passes = 0

function Check([string]$name, [bool]$ok, [string]$detail) {
    if ($ok) { $script:passes++; Write-Host "  PASS  $name" -ForegroundColor Green }
    else { $script:failures++; Write-Host "  FAIL  $name -- $detail" -ForegroundColor Red }
}
function Set-Mode([string]$mode) { Invoke-RestMethod -Method Post "$Gateway/__mode/$mode" | Out-Null }
function Post-Json([string]$path) {
    Invoke-RestMethod -Method Post "$Api$path" -ContentType 'application/json' -Body '{}' -TimeoutSec 60
}

$config = Invoke-RestMethod "$Api/config/strategy"
if (-not $config.llmConfigured) { throw "Backend at $Api has no LLM configured; start it with LLM_BASE_URL=$Gateway" }
Invoke-RestMethod -Method Put "$Api/config/strategy" -ContentType 'application/json' -Body '{"pricing":"ai","reorder":"ai"}' | Out-Null

# mode, expected pricing strategy, expected reorder strategy, text the fallback reason must contain
$cases = @(
    @('ok',       'ai',   'ai',   ''),
    @('fenced',   'ai',   'ai',   ''),
    @('mismatch', 'ai',   'ai',   ''),
    @('prose',    'rule', 'rule', 'ai:'),
    @('badjson',  'rule', 'rule', 'ai:'),
    @('absurd',   'rule', 'rule', 'ai:'),
    @('zero',     'rule', 'rule', 'ai:'),
    @('fraction', 'ai',   'rule', 'ai:'),
    @('missing',  'rule', 'rule', 'reasoning'),
    @('empty',    'rule', 'rule', 'ai:'),
    @('http429',  'rule', 'rule', 'HTTP 429'),
    @('http500',  'rule', 'rule', 'HTTP 500'),
    @('http401',  'rule', 'rule', 'HTTP 401'),
    @('slow',     'rule', 'rule', 'timed out')
)

Write-Host "Manual suggestions on $ProductId, one per gateway mode"
foreach ($c in $cases) {
    $mode, $wantPricing, $wantReorder, $reasonText = $c
    Set-Mode $mode
    $p = Post-Json "/products/$ProductId/suggest-pricing"
    $r = Post-Json "/products/$ProductId/suggest-reorder"
    foreach ($pair in @(@('pricing', $p, $wantPricing), @('reorder', $r, $wantReorder))) {
        $kind, $s, $want = $pair
        $ok = $s.strategyName -eq $want
        if ($want -eq 'rule') { $ok = $ok -and $s.fallbackReason -and $s.fallbackReason.Contains($reasonText) -and -not $s.fallbackReason.Contains('null') }
        else { $ok = $ok -and -not $s.fallbackReason }
        Check "$mode / $kind -> $want" $ok "got strategy=$($s.strategyName) fallback='$($s.fallbackReason)'"
    }
    if ($mode -eq 'mismatch') {
        Check 'mismatch / direction recomputed from the prices' ($p.direction -eq 'INCREASE') "direction=$($p.direction)"
    }
    if ($mode -eq 'absurd' -or $mode -eq 'zero') {
        $ratio = [double]$p.recommendedPrice / [double]$p.currentPrice
        Check "$mode / fallback price within guardrails" ($ratio -ge 0.5 -and $ratio -le 1.5) "price $($p.recommendedPrice) vs $($p.currentPrice)"
    }
}

Write-Host 'Headers sent to the gateway'
Set-Mode 'ok'
Post-Json "/products/$ProductId/suggest-pricing" | Out-Null
$call = (Invoke-RestMethod "$Gateway/__calls").calls[0]
Check 'Authorization header sent' ($call.authorization -eq 'present') "authorization=$($call.authorization)"
Check 'product header sent' ([bool]$call.productHeader) "product=$($call.productHeader)"

Write-Host 'Async agent path: low stock while the gateway returns HTTP 500'
Set-Mode 'http500'
$target = Invoke-RestMethod "$Api/products/PRD-002"
Invoke-RestMethod -Method Patch "$Api/products/PRD-002/stock" -ContentType 'application/json' `
    -Body (@{ stockLevel = [int]$target.reorderThreshold - 5 } | ConvertTo-Json) | Out-Null
$deadline = (Get-Date).AddSeconds(30)
do {
    Start-Sleep -Seconds 1
    $ap = @(Invoke-RestMethod "$Api/pricing-suggestions?productId=PRD-002&status=PENDING") | Where-Object { $_.triggerReason -eq 'INVENTORY_LOW' }
    $ar = @(Invoke-RestMethod "$Api/reorder-suggestions?productId=PRD-002&status=PENDING") | Where-Object { $_.triggerReason -eq 'INVENTORY_LOW' }
} while ((-not $ap -or -not $ar) -and (Get-Date) -lt $deadline)
Check 'async pricing suggestion created by rule fallback' ($ap -and $ap.strategyName -eq 'rule' -and $ap.fallbackReason -like '*HTTP 500*') "got $($ap | ConvertTo-Json -Compress)"
Check 'async reorder suggestion created by rule fallback' ($ar -and $ar.strategyName -eq 'rule' -and $ar.fallbackReason -like '*HTTP 500*') "got $($ar | ConvertTo-Json -Compress)"

# Last, because the backend remembers that JSON mode is unsupported until it restarts.
Write-Host 'Gateway that rejects response_format'
Set-Mode 'nojsonmode'
$p = Post-Json "/products/$ProductId/suggest-pricing"
$calls = (Invoke-RestMethod "$Gateway/__calls").calls
Check 'retried without JSON mode and got an AI answer' ($p.strategyName -eq 'ai' -and $calls.Count -eq 2 -and $calls[0].jsonMode -and -not $calls[1].jsonMode) "strategy=$($p.strategyName) calls=$($calls | ConvertTo-Json -Compress)"
Set-Mode 'ok'

Write-Host ''
Write-Host "$($script:passes) passed, $($script:failures) failed" -ForegroundColor $(if ($script:failures) { 'Red' } else { 'Green' })
if ($script:failures) { exit 1 }
