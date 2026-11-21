# ============================================================
#  云岭智游 · 检索评测脚本
#
#  用法（在 D:\dev\yunling-starter\eval 目录下）：
#      powershell -ExecutionPolicy Bypass -File .\run_eval.ps1
#
#  前置条件：应用已在 http://localhost:8080 运行
#
#  它做三件事：
#    1. 逐条把 questions.json 里的问题发给 /api/chat
#    2. 核对返回的 citations 里有没有正确答案
#    3. 算命中率并输出表格 + CSV
# ============================================================

param(
    [string]$BaseUrl   = "http://localhost:8080",
    [int]   $TopK      = 3,
    [string]$Questions = "questions.json",
    [string]$OutCsv    = "eval_result.csv"
)

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# ---------- 1. 读题库 ----------
if (-not (Test-Path $Questions)) {
    Write-Host "找不到题库文件：$Questions" -ForegroundColor Red
    exit 1
}

$items = Get-Content $Questions -Raw -Encoding UTF8 | ConvertFrom-Json
Write-Host ""
Write-Host "题库共 $($items.Count) 条，开始评测（TopK=$TopK）..."
Write-Host ""

# ---------- 2. 逐条请求 ----------
$rows = @()
$index = 0

foreach ($item in $items) {

    $index++
    Write-Host ("  [{0,2}/{1}] {2}" -f $index, $items.Count, $item.question) -NoNewline

    $payload = @{ question = $item.question } | ConvertTo-Json -Compress
    $bytes   = [System.Text.Encoding]::UTF8.GetBytes($payload)

    try {
        $resp = Invoke-RestMethod -Uri "$BaseUrl/api/chat" -Method Post `
                    -ContentType "application/json; charset=utf-8" `
                    -Body $bytes -TimeoutSec 120
    }
    catch {
        Write-Host "  -> 请求失败" -ForegroundColor Red
        $rows += [pscustomobject]@{
            id = $item.id; type = $item.type; question = $item.question
            expected = "?"; got = "请求失败"; hit = "ERR"; latencyMs = 0; rank = "-"
        }
        continue
    }

    # 取前 TopK 条的标题
    $titles = @()
    if ($resp.citations) {
        foreach ($c in $resp.citations) { $titles += [string]$c.title }
    }
    if ($titles.Count -gt $TopK) { $titles = $titles[0..($TopK - 1)] }

    $titlesText = "（无）"
    if ($titles.Count -gt 0) { $titlesText = $titles -join " | " }

    # ---------- 3. 判定 ----------
    $hit  = "MISS"
    $rank = "-"

    if ($item.type -eq "reject") {
        # 拒答题：必须一条引用都没有
        if ($titles.Count -eq 0) { $hit = "HIT" } else { $hit = "FALSE" }
    }
    else {
        # 可答题：正确答案出现在前 TopK 里就算命中，并记录排第几
        for ($i = 0; $i -lt $titles.Count; $i++) {
            foreach ($exp in $item.expected) {
                if ($titles[$i] -eq $exp) {
                    $hit  = "HIT"
                    $rank = $i + 1
                    break
                }
            }
            if ($hit -eq "HIT") { break }
        }
    }

    $color = "Gray"
    if ($hit -eq "HIT")   { $color = "Green" }
    if ($hit -eq "MISS")  { $color = "Yellow" }
    if ($hit -eq "FALSE") { $color = "Red" }

    Write-Host ("  -> {0}  rank={1}  引用：{2}" -f $hit, $rank, $titlesText) -ForegroundColor $color

    $expectedText = "（应拒答）"
    if ($item.expected.Count -gt 0) { $expectedText = $item.expected -join "/" }

    $rows += [pscustomobject]@{
        id        = $item.id
        type      = $item.type
        question  = $item.question
        expected  = $expectedText
        got       = $titlesText
        hit       = $hit
        latencyMs = $resp.latencyMs
        rank      = $rank
    }
}

# ---------- 4. 统计 ----------
Write-Host ""
Write-Host ("=" * 72)

$answerable = @($rows | Where-Object { $_.type -ne "reject" })
$rejects    = @($rows | Where-Object { $_.type -eq "reject" })

$ansHit   = @($answerable | Where-Object { $_.hit -eq "HIT" }).Count
$rejRight = @($rejects    | Where-Object { $_.hit -eq "HIT" }).Count

$recall    = 0
$rejectAcc = 0
$overall   = 0
if ($answerable.Count -gt 0) { $recall    = [math]::Round(100.0 * $ansHit   / $answerable.Count, 1) }
if ($rejects.Count    -gt 0) { $rejectAcc = [math]::Round(100.0 * $rejRight / $rejects.Count,    1) }
if ($rows.Count       -gt 0) { $overall   = [math]::Round(100.0 * ($ansHit + $rejRight) / $rows.Count, 1) }

$latencies = @($rows | Where-Object { $_.latencyMs -gt 0 } | ForEach-Object { $_.latencyMs })
$avgLat = 0
$maxLat = 0
if ($latencies.Count -gt 0) {
    $avgLat = [math]::Round(($latencies | Measure-Object -Average).Average)
    $maxLat = ($latencies | Measure-Object -Maximum).Maximum
}

Write-Host ("Recall@{0}   : {1}%   ({2}/{3} 道可答题命中)" -f $TopK, $recall, $ansHit, $answerable.Count) -ForegroundColor Green
Write-Host ("拒答准确率   : {0}%   ({1}/{2} 道该拒的确实拒了)" -f $rejectAcc, $rejRight, $rejects.Count) -ForegroundColor Green
Write-Host ("综合准确率   : {0}%" -f $overall) -ForegroundColor Green
Write-Host ("平均延迟     : {0} ms" -f $avgLat)
Write-Host ("最大延迟     : {0} ms" -f $maxLat)
Write-Host ("=" * 72)

# ---------- 5. 失败案例 ----------
$failures = @($rows | Where-Object { $_.hit -ne "HIT" })
if ($failures.Count -gt 0) {
    Write-Host ""
    Write-Host "失败案例（这些是写报告的素材）：" -ForegroundColor Yellow
    foreach ($f in $failures) {
        Write-Host ("  [{0}] {1}" -f $f.hit, $f.question) -ForegroundColor Yellow
        Write-Host ("       期望：{0}" -f $f.expected) -ForegroundColor DarkGray
        Write-Host ("       实际：{0}" -f $f.got) -ForegroundColor DarkGray
    }
}

# ---------- 6. 导出 CSV ----------
$rows | Export-Csv -Path $OutCsv -NoTypeInformation -Encoding UTF8
Write-Host ""
Write-Host "明细已保存到 $OutCsv（Excel 可以直接打开）"
