# 挑战 D（Agent+ / ACP）阶段 1 冒烟测试
# 前置：后端已启动（H2 内存库，商品数据由 DataInitializer 自动初始化）
#
# 用法：
#   powershell -File scripts/agent-smoke.ps1
#   powershell -File scripts/agent-smoke.ps1 -BaseUrl http://192.168.1.10:8080 -ApiKey your-key
#   powershell -File scripts/agent-smoke.ps1 -IncludeRateLimit    # 额外验证 429（会连发 140 次请求）

param(
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$ApiKey = 'agent-demo-key-2026',
    [switch]$IncludeRateLimit
)

$ErrorActionPreference = 'Stop'
$script:pass = 0
$script:fail = 0

Add-Type -AssemblyName System.Net.Http

# 用 HttpClient 而非 Invoke-WebRequest：后者遇到 401 会自动尝试认证并重发，
# 导致取到的错误响应体为空，无法校验 ACP 错误对象。
function Call {
    param([string]$Method, [string]$Path, [string]$Key)
    $client = New-Object System.Net.Http.HttpClient
    $client.Timeout = [TimeSpan]::FromSeconds(15)
    $request = New-Object System.Net.Http.HttpRequestMessage((New-Object System.Net.Http.HttpMethod($Method)), "$BaseUrl$Path")
    if ($Key) { $request.Headers.Add('Authorization', "Bearer $Key") }
    try {
        $response = $client.SendAsync($request).GetAwaiter().GetResult()
        $body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        $headers = @{}
        foreach ($h in $response.Headers) { $headers[$h.Key] = ($h.Value -join ',') }
        foreach ($h in $response.Content.Headers) { $headers[$h.Key] = ($h.Value -join ',') }
        return @{ status = [int]$response.StatusCode; body = $body; headers = $headers }
    } catch {
        return @{ status = -1; body = $_.Exception.Message; headers = @{} }
    } finally {
        if ($response) { $response.Dispose() }
        $request.Dispose()
        $client.Dispose()
    }
}

function Check {
    param([string]$Name, [bool]$Ok, [string]$Detail)
    if ($Ok) {
        $script:pass++
        Write-Host "[PASS] $Name" -ForegroundColor Green
    } else {
        $script:fail++
        Write-Host "[FAIL] $Name -> $Detail" -ForegroundColor Red
    }
}

Write-Host "== 目标: $BaseUrl =="

# 1. 未带鉴权
$r = Call 'GET' '/api/agent/feed' $null
Check '未带 Authorization 返回 401' ($r.status -eq 401) "status=$($r.status)"
Check '401 错误体 code=UNAUTHORIZED' ($r.body -match '"code"\s*:\s*"UNAUTHORIZED"') $r.body

# 2. 错误密钥
$r = Call 'GET' '/api/agent/feed' 'wrong-key'
Check '错误密钥返回 401' ($r.status -eq 401) "status=$($r.status)"

# 3. 发现文档（公开，不需要鉴权）
$r = Call 'GET' '/.well-known/acp.json' $null
Check '发现文档返回 200' ($r.status -eq 200) "status=$($r.status)"
Check '发现文档声明 product_feed' ($r.body -match '"product_feed"') $r.body
Check '发现文档声明 product_detail' ($r.body -match '"product_detail"') $r.body

# 4. feed 正常返回
$feed = Call 'GET' '/api/agent/feed?page=1&size=50' $ApiKey
Check 'feed 返回 200' ($feed.status -eq 200) "status=$($feed.status)"
Check 'feed 带 API-Version 响应头' ($feed.headers['API-Version'] -ne $null) "headers=$($feed.headers)"

$data = $null
try { $data = $feed.body | ConvertFrom-Json } catch { }
Check 'feed 可被解析为 JSON' ($null -ne $data) $feed.body
if ($null -ne $data) {
    Check 'feed 含 total 字段' ($null -ne $data.total) 'total 缺失'
    Check 'feed 至少一条商品' ($data.products.Count -gt 0) 'products 为空（商品种子数据未初始化？）'
    $first = $data.products[0]
    Check 'price 为整数（分）' ($first.price -is [int] -or $first.price -is [long]) "price=$($first.price)"
    Check 'sku 形如 SKU-{id}' ($first.sku -eq ("SKU-" + $first.id)) "sku=$($first.sku) id=$($first.id)"
    Check 'images 为绝对地址' ($feed.body -match '"images"\s*:\s*\[\s*"https?://') 'images 仍是相对路径'
    Check 'created_at 带 UTC 时区' ("$($first.created_at)" -match 'Z$|\+00:00$') "created_at=$($first.created_at)"
}

# 5. 分页边界收敛
$r = Call 'GET' '/api/agent/feed?page=0&size=999' $ApiKey
$b = $null
try { $b = $r.body | ConvertFrom-Json } catch { }
Check 'page=0 回落为 1' ($b -and $b.page -eq 1) "page=$($b.page)"
Check 'size=999 收敛为 100' ($b -and $b.size -eq 100) "size=$($b.size)"

# 6. 商品详情
if ($null -ne $data -and $data.products.Count -gt 0) {
    $id = "$($data.products[0].id)"
    $r = Call 'GET' "/api/agent/products/$id" $ApiKey
    Check '详情返回 200' ($r.status -eq 200) "status=$($r.status)"
    $d = $null
    try { $d = $r.body | ConvertFrom-Json } catch { }
    Check '详情 id 与请求一致' ($d -and "$($d.id)" -eq $id) "id=$($d.id) expect=$id"
}

# 7. 详情不存在 → 404
$r = Call 'GET' '/api/agent/products/999999' $ApiKey
Check '不存在商品返回 404' ($r.status -eq 404) "status=$($r.status)"
Check '404 错误体 code=PRODUCT_NOT_FOUND' ($r.body -match '"code"\s*:\s*"PRODUCT_NOT_FOUND"') $r.body

# 8. 路径参数非法 → 400（框架层异常不得落成 500）
$r = Call 'GET' '/api/agent/products/abc' $ApiKey
Check '非法 id 返回 400' ($r.status -eq 400) "status=$($r.status)"
Check '400 错误体 code=INVALID_PARAMS' ($r.body -match '"code"\s*:\s*"INVALID_PARAMS"') $r.body

# 9. 限流（可选）
if ($IncludeRateLimit) {
    $hit = $null
    for ($i = 0; $i -lt 140; $i++) {
        $x = Call 'GET' '/api/agent/feed?page=1&size=1' $ApiKey
        if ($x.status -eq 429) { $hit = $x; break }
    }
    Check '超过每分钟额度返回 429' ($null -ne $hit) '连发 140 次仍未触发限流（检查 rate-limit-per-minute）'
    if ($null -ne $hit) {
        Check '429 带 Retry-After 头' ($hit.headers['Retry-After'] -ne $null) "headers=$($hit.headers)"
        Check '429 错误体 code=RATE_LIMITED' ($hit.body -match '"code"\s*:\s*"RATE_LIMITED"') $hit.body
    }
}

Write-Host ''
Write-Host ("结果：PASS={0}  FAIL={1}" -f $script:pass, $script:fail)
if ($script:fail -gt 0) { exit 1 }
