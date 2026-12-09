# End-to-end API test of StockPulse: triggers, the async agent, dedupe, accept/reject side effects,
# the runtime strategy switch and error codes. Runs on Windows PowerShell 5.1 and PowerShell 7.
#
# Needs a FRESH seed (the demand-spike numbers assume it). Works with or without an LLM: AI answers and
# rule fallbacks are both accepted, since this checks the flow, not the advice.
#
#   .\scripts\api-smoke-test.ps1                              # backend on http://localhost:8080
#   .\scripts\api-smoke-test.ps1 -Api http://localhost:8082
param(
    [string]$Api = 'http://localhost:8080',
    [int]$WaitSeconds = 60   # how long to wait for the async agent (an LLM call can take a few seconds)
)
$ErrorActionPreference = 'Stop'
$script:failures = 0
$script:passes = 0

function Check([string]$name, [bool]$ok, [string]$detail = '') {
    if ($ok) { $script:passes++; Write-Host "  PASS  $name $detail" -ForegroundColor Green }
    else { $script:failures++; Write-Host "  FAIL  $name $detail" -ForegroundColor Red }
}
function Api([string]$method, [string]$path, $body = $null) {
    $p = @{ Method = $method; Uri = "$Api$path"; ContentType = 'application/json'; TimeoutSec = 120 }
    $p.Body = if ($null -ne $body) { $body | ConvertTo-Json -Compress } else { '{}' }
    if ($method -eq 'GET') { $p.Remove('Body') }
    $r = Invoke-RestMethod @p
    return $r
}
function Status([string]$method, [string]$path, [string]$raw = $null) {
    try {
        $p = @{ Method = $method; Uri = "$Api$path"; ContentType = 'application/json'; UseBasicParsing = $true }
        if ($raw) { $p.Body = $raw }
        return (Invoke-WebRequest @p).StatusCode
    } catch { return [int]$_.Exception.Response.StatusCode }
}
function Pending([string]$kind, [string]$productId, [string]$trigger) {
    return ,@(Api GET "/$kind-suggestions?status=PENDING" | Where-Object { $_.productId -eq $productId -and $_.triggerReason -eq $trigger })
}
# Polls until both a pricing and a reorder suggestion for this product and trigger are pending.
function WaitForPair([string]$productId, [string]$trigger) {
    $deadline = (Get-Date).AddSeconds($WaitSeconds)
    do {
        Start-Sleep -Milliseconds 500
        $p = Pending pricing $productId $trigger
        $r = Pending reorder $productId $trigger
    } while (($p.Count -eq 0 -or $r.Count -eq 0) -and (Get-Date) -lt $deadline)
    return ,@($p.Count, $r.Count)
}
function AdviceOk($s) { return ($s.strategyName -eq 'ai' -and -not $s.fallbackReason) -or ($s.strategyName -eq 'rule' -and $s.fallbackReason -like 'ai:*') }

$cfg = Api GET '/config/strategy'
Write-Host "Backend $Api, LLM configured: $($cfg.llmConfigured)"
Api PUT '/config/strategy' @{ pricing = 'ai'; reorder = 'ai' } | Out-Null

Write-Host '== Demand spike (fresh seed: apparel peers average 7, so the spike threshold is 21)'
$p8 = Api GET '/products/PRD-008'
$n = 0
while ($p8.demandVelocity -le 21 -and $p8.stockLevel -gt 0) { $p8 = Api POST '/products/PRD-008/orders'; $n++ }
Write-Host "      $n orders -> velocity $($p8.demandVelocity), stock $($p8.stockLevel)"
$c = WaitForPair PRD-008 DEMAND_SPIKE
Check 'DEMAND_SPIKE pricing and reorder queued' ($c[0] -eq 1 -and $c[1] -eq 1) "(pricing $($c[0]), reorder $($c[1]))"
$c = WaitForPair PRD-008 INVENTORY_LOW
Check 'INVENTORY_LOW also queued for PRD-008' ($c[0] -eq 1 -and $c[1] -eq 1) "(pricing $($c[0]), reorder $($c[1]))"
Check 'PRD-008 status PRICE_REVIEW_PENDING' ((Api GET '/products/PRD-008').status -eq 'PRICE_REVIEW_PENDING')
Check 'spike advice is AI or a recorded fallback' (AdviceOk (Pending pricing PRD-008 DEMAND_SPIKE)[0])

Write-Host '== Inventory low: one order on PRD-003'
$p3 = Api GET '/products/PRD-003'
$sw = [Diagnostics.Stopwatch]::StartNew()
$after = Api POST '/products/PRD-003/orders' @{ quantity = 1 }
$sw.Stop()
Check 'order returns immediately (agent is async)' ($sw.ElapsedMilliseconds -lt 1000) "($($sw.ElapsedMilliseconds) ms)"
Check 'stock -1, velocity +1' ($after.stockLevel -eq $p3.stockLevel - 1 -and $after.demandVelocity -eq $p3.demandVelocity + 1) "($($p3.stockLevel)->$($after.stockLevel), v $($p3.demandVelocity)->$($after.demandVelocity))"
$c = WaitForPair PRD-003 INVENTORY_LOW
Check 'INVENTORY_LOW pricing and reorder queued' ($c[0] -eq 1 -and $c[1] -eq 1) "(pricing $($c[0]), reorder $($c[1]))"

Write-Host '== Dedupe: two more orders on PRD-003'
Api POST '/products/PRD-003/orders' | Out-Null
Api POST '/products/PRD-003/orders' | Out-Null
Start-Sleep -Seconds 3
Check 'still one pending pricing per trigger' ((Pending pricing PRD-003 INVENTORY_LOW).Count -eq 1)
Check 'still one pending reorder per trigger' ((Pending reorder PRD-003 INVENTORY_LOW).Count -eq 1)

Write-Host '== Accept pricing on PRD-003'
$ps = (Pending pricing PRD-003 INVENTORY_LOW)[0]
$others = @(Api GET '/pricing-suggestions?status=PENDING' | Where-Object { $_.productId -eq 'PRD-003' -and $_.id -ne $ps.id })
$acc = Api PATCH "/pricing-suggestions/$($ps.id)" @{ status = 'ACCEPTED' }
Check 'suggestion ACCEPTED with decidedAt' ($acc.status -eq 'ACCEPTED' -and $acc.decidedAt)
Check 'currentPrice updated' ([decimal](Api GET '/products/PRD-003').currentPrice -eq [decimal]$ps.recommendedPrice) "($($ps.currentPrice) -> $($ps.recommendedPrice))"
foreach ($o in $others) {
    $now = Api GET '/pricing-suggestions?productId=PRD-003' | Where-Object { $_.id -eq $o.id }
    Check "other pending pricing $($o.id) ($($o.triggerReason)) SUPERSEDED" ($now.status -eq 'SUPERSEDED')
}

Write-Host '== Accept reorder on PRD-003'
$before = Api GET '/products/PRD-003'
$rs = (Pending reorder PRD-003 INVENTORY_LOW)[0]
Api PATCH "/reorder-suggestions/$($rs.id)" @{ status = 'ACCEPTED' } | Out-Null
$prod = Api GET '/products/PRD-003'
Check 'stock += recommendedQuantity' ($prod.stockLevel -eq $before.stockLevel + $rs.recommendedQuantity) "($($before.stockLevel) + $($rs.recommendedQuantity) = $($prod.stockLevel))"
$hist = Api GET '/products/PRD-003/inventory-history'
Check 'INBOUND ledger row' ($hist[0].changeType -eq 'INBOUND' -and $hist[0].delta -eq $rs.recommendedQuantity)
Start-Sleep -Seconds 2
$pendingLeft = @(Api GET '/pricing-suggestions?status=PENDING' | Where-Object productId -eq 'PRD-003').Count + @(Api GET '/reorder-suggestions?status=PENDING' | Where-Object productId -eq 'PRD-003').Count
$status3 = (Api GET '/products/PRD-003').status
Check 'nothing pending and restocked -> ACTIVE' ($pendingLeft -eq 0 -and $status3 -eq 'ACTIVE') "(pending=$pendingLeft, status=$status3)"

Write-Host '== Reject pricing on PRD-008'
$sp = (Pending pricing PRD-008 DEMAND_SPIKE)[0]
$price8 = (Api GET '/products/PRD-008').currentPrice
$rej = Api PATCH "/pricing-suggestions/$($sp.id)" @{ status = 'REJECTED' }
Check 'REJECTED and price unchanged' ($rej.status -eq 'REJECTED' -and (Api GET '/products/PRD-008').currentPrice -eq $price8)

Write-Host '== Runtime strategy switch and manual suggestions'
$cfg = Api PUT '/config/strategy' @{ pricing = 'rule' }
Check 'switched to rule without restart' ($cfg.pricing -eq 'rule')
$m1 = Api POST '/products/PRD-001/suggest-pricing'
Check 'manual pricing uses rule, no fallback' ($m1.strategyName -eq 'rule' -and -not $m1.fallbackReason -and $m1.triggerReason -eq 'MANUAL')
Api PUT '/config/strategy' @{ pricing = 'ai' } | Out-Null
$m2 = Api POST '/products/PRD-001/suggest-pricing'
Check 'switched back to ai: AI answer or a recorded fallback' (AdviceOk $m2) "(strategy=$($m2.strategyName) fallback='$($m2.fallbackReason)')"
$m1now = Api GET '/pricing-suggestions?productId=PRD-001' | Where-Object { $_.id -eq $m1.id }
Check 'repeat manual supersedes the previous manual' ($m1now.status -eq 'SUPERSEDED')
$mr = Api POST '/products/PRD-001/suggest-reorder'
Check 'manual reorder created' ($mr.recommendedQuantity -ge 1 -and $mr.triggerReason -eq 'MANUAL')

Write-Host '== Other triggers: PATCH stock, create product'
Api PATCH '/products/PRD-005/stock' @{ stockLevel = 6 } | Out-Null
$c = WaitForPair PRD-005 INVENTORY_LOW
Check 'PATCH stock below threshold -> INVENTORY_LOW' ($c[0] -eq 1 -and $c[1] -eq 1) "(pricing $($c[0]), reorder $($c[1]))"
$sku = 'SKU-TEST-' + (Get-Random -Maximum 99999)
$created = Api POST '/products' @{ sku = $sku; name = 'Test Blanket'; category = 'HOME'; currentPrice = 64.99; stockLevel = 4; reorderThreshold = 10; costPrice = 30; marginFloor = 0.25 }
Check 'create -> new PRD id' ($created.id -like 'PRD-*') "($($created.id))"
$c = WaitForPair $created.id INITIAL
Check 'new low-stock product -> INITIAL suggestions' ($c[0] -eq 1 -and $c[1] -eq 1) "(pricing $($c[0]), reorder $($c[1]))"

Write-Host '== Error cases'
Check '400 invalid body' ((Status POST '/products' '{"sku":"BAD-1","category":"HOME","currentPrice":-5,"stockLevel":1,"reorderThreshold":1}') -eq 400)
Check '400 malformed JSON' ((Status POST '/products' '{"sku":') -eq 400)
Check '400 bad enum in query' ((Status GET '/products?category=TOYS') -eq 400)
Check '400 unknown strategy' ((Status PUT '/config/strategy' '{"pricing":"magic"}') -eq 400)
Check '404 unknown product' ((Status GET '/products/PRD-999') -eq 404)
Check '404 unknown suggestion' ((Status PATCH '/pricing-suggestions/999999' '{"status":"ACCEPTED"}') -eq 404)
Check '409 order on out-of-stock PRD-006' ((Status POST '/products/PRD-006/orders' '{"quantity":1}') -eq 409)
Check '409 duplicate SKU' ((Status POST '/products' "{`"sku`":`"$sku`",`"name`":`"x`",`"category`":`"HOME`",`"currentPrice`":1,`"stockLevel`":1,`"reorderThreshold`":1}") -eq 409)
Check '409 re-deciding a decided suggestion' ((Status PATCH "/pricing-suggestions/$($ps.id)" '{"status":"REJECTED"}') -eq 409)
Check '400 decision must be ACCEPTED or REJECTED' ((Status PATCH "/pricing-suggestions/$($sp.id)" '{"status":"PENDING"}') -eq 400)
Check '400 negative stock' ((Status PATCH '/products/PRD-001/stock' '{"stockLevel":-1}') -eq 400)

Write-Host ''
Write-Host "$($script:passes) passed, $($script:failures) failed" -ForegroundColor $(if ($script:failures) { 'Red' } else { 'Green' })
if ($script:failures) { exit 1 }
