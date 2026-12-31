# Agent+ 智能体接入自测脚本（ACP 协议）
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File scripts\verify-acp.ps1
# 可指定其他基地址：-BaseUrl https://your-domain

param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$ApiKey = "mall-acp-key-2026",
    [string]$Version = "2026-11-19"
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$script:pass = 0
$script:fail = 0

function Check($name, $actual, $expected) {
    if ("$actual" -eq "$expected") {
        $script:pass++
        Write-Host ("  [PASS] {0} -> {1}" -f $name, $actual) -ForegroundColor Green
    } else {
        $script:fail++
        Write-Host ("  [FAIL] {0} -> 期望 {1}，实际 {2}" -f $name, $expected, $actual) -ForegroundColor Red
    }
}

# 统一请求入口：返回 @{ code; raw; json }
function Call {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [switch]$NoAuth,
        [switch]$Idem,
        [string]$IdemKey,
        [hashtable]$Headers
    )
    $h = @{ "API-Version" = $Version }
    if (-not $NoAuth) { $h["Authorization"] = "Bearer $ApiKey" }
    if ($Idem) {
        $h["Idempotency-Key"] = $(if ($IdemKey) { $IdemKey } else { [guid]::NewGuid().ToString() })
    }
    if ($Headers) { foreach ($k in $Headers.Keys) { $h[$k] = $Headers[$k] } }

    $p = @{ Uri = "$BaseUrl$Path"; Method = $Method; Headers = $h; UseBasicParsing = $true }
    if ($null -ne $Body) {
        # 必须显式转 UTF-8 字节，PS 5.1 默认按 ISO-8859-1 发送会让中文变乱码
        $json = $Body | ConvertTo-Json -Depth 8 -Compress
        $p["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
        $p["ContentType"] = "application/json; charset=utf-8"
    }

    $raw = ""
    $code = 0
    try {
        $r = Invoke-WebRequest @p
        $code = [int]$r.StatusCode
        # PS 5.1 默认按 ISO-8859-1 解码，中文会乱码；直接按 UTF-8 读原始字节
        $bytes = $r.RawContentStream.ToArray()
        $raw = [System.Text.Encoding]::UTF8.GetString($bytes)
    } catch {
        $resp = $_.Exception.Response
        if ($resp) {
            $code = [int]$resp.StatusCode
            # 直接读响应流，兼容 401/404/409 等各类错误正文
            try {
                $stream = $resp.GetResponseStream()
                if ($stream) {
                    $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
                    $raw = $reader.ReadToEnd()
                    $reader.Close()
                }
            } catch { $null }
        }
        if (-not $raw -and $_.ErrorDetails -and $_.ErrorDetails.Message) {
            $raw = $_.ErrorDetails.Message
        }
    }

    $obj = $null
    if ($raw) { try { $obj = $raw | ConvertFrom-Json } catch { $null } }
    return @{ code = $code; raw = $raw; json = $obj }
}

Write-Host "`n=== 0. 服务可达性与发现文档 ===" -ForegroundColor Cyan
$disc = Call -Method GET -Path "/.well-known/acp.json" -NoAuth
Check "发现文档可访问" $disc.code 200
Check "协议名称 acp" $disc.json.protocol.name "acp"
Check "支持版本" $disc.json.protocol.supported_versions[0] $Version
if ($disc.json.endpoints.product_feed) { Write-Host ("  feed 地址：" + $disc.json.endpoints.product_feed) -ForegroundColor DarkGray }

Write-Host "`n=== 1. 协议层校验 ===" -ForegroundColor Cyan
Check "缺少鉴权头 401" (Call -Method GET -Path "/api/agent/feed" -NoAuth).code 401
Check "错误 key 401" (Call -Method GET -Path "/api/agent/feed" -Headers @{ "Authorization" = "Bearer wrong" }).code 401
$noVer = Call -Method GET -Path "/api/agent/feed" -Headers @{ "API-Version" = "" }
Check "缺少版本头 400" $noVer.code 400
Check "缺版本头错误码" $noVer.json.code "INVALID_PARAMS"
Check "缺版本头定位 param" $noVer.json.param '$.headers.API-Version'
$badVer = Call -Method GET -Path "/api/agent/feed" -Headers @{ "API-Version" = "2020-01-01" }
Check "版本不匹配 400" $badVer.code 400
Check "版本不匹配错误码" $badVer.json.code "INVALID_PARAMS"
Check "POST 缺幂等键 400" (Call -Method POST -Path "/carts" -Body @{ line_items = @(@{ id = "SKU-1"; quantity = 1 }) }).code 400

Write-Host "`n=== 2. 阶段1：商品发现 ===" -ForegroundColor Cyan
$feed = Call -Method GET -Path "/api/agent/feed?page=1&size=20"
Check "feed 可访问" $feed.code 200
Check "feed 返回分页信息" ([bool]($null -ne $feed.json.total)) $true
# 优先选有库存的商品，避免反复自测后库存耗尽导致下单用例失败
$first = $feed.json.products | Where-Object { $_.stock -gt 0 } | Select-Object -First 1
if (-not $first) { $first = $feed.json.products[0] }
Write-Host ("  首个商品：" + $first.sku + " / " + $first.name) -ForegroundColor DarkGray
Write-Host ("  价格(分)=" + $first.price + " 库存=" + $first.stock) -ForegroundColor DarkGray
Check "价格为正整数分" ([int]$first.price -gt 0) $true
Check "图片为绝对地址" ([bool]($first.images[0] -like "http*")) $true
Check "含 SKU 与描述字段" ([bool](($first.sku -like "SKU-*") -and $first.description)) $true
Check "分页越界 400" (Call -Method GET -Path "/api/agent/feed?page=0&size=10").code 400
Check "size 越界 400" (Call -Method GET -Path "/api/agent/feed?page=1&size=500").code 400

Write-Host "`n=== 3. 阶段2：购物车 ===" -ForegroundColor Cyan
$sku = $first.sku
$cartBody = @{
    line_items = @(@{ id = $sku; quantity = 1 })
    buyer      = @{ id = "selftest"; name = "自测顾客"; phone = "13900008888"; email = "t@example.com" }
}
$cart = Call -Method POST -Path "/carts" -Body $cartBody -Idem
Check "创建购物车 201" $cart.code 201
$cartId = $cart.json.id
Check "币种 CNY" $cart.json.currency "CNY"
Check "含 total 汇总" $cart.json.totals[-1].type "total"
Check "含 continue_url" ([bool]($cart.json.continue_url -like "http*")) $true
Check "含 expires_at" ([bool]($cart.json.expires_at -like "*Z")) $true
Check "查询购物车 200" (Call -Method GET -Path "/carts/$cartId").code 200
$upd = Call -Method PUT -Path "/carts/$cartId" -Body @{ line_items = @(@{ id = $sku; quantity = 2 }) } -Idem
Check "更新购物车 200" $upd.code 200
Check "更新后数量为 2" $upd.json.line_items[0].quantity 2
Check "购物车不存在 404" (Call -Method GET -Path "/carts/cart_not_exist").code 404
$nf = Call -Method GET -Path "/carts/cart_not_exist"
Check "购物车不存在错误码" $nf.json.code "CART_NOT_FOUND"

Write-Host "`n=== 4. 阶段3：结算会话 ===" -ForegroundColor Cyan
$buyer = @{ name = "自测顾客"; phone = "13900008888" }
$addr = @{ recipient = "自测顾客"; phone = "13900008888"; address = "杭州市西湖区测试路 1 号" }
$sess = Call -Method POST -Path "/checkout_sessions" -Body @{ line_items = @(@{ id = $sku; quantity = 1 }); buyer = $buyer } -Idem
Check "创建会话 201" $sess.code 201
$sid = $sess.json.id
Check "初始状态 in_progress" $sess.json.status "in_progress"
Check "含 complete 链接" ([bool](($sess.json.links | Where-Object { $_.rel -eq "complete" }).href -like "http*")) $true

# 库存不足：数量远超实际库存
$big = Call -Method POST -Path "/checkout_sessions" -Body @{ line_items = @(@{ id = $sku; quantity = 9999 }); buyer = $buyer } -Idem
$bigId = $big.json.id
$bigDone = Call -Method POST -Path "/checkout_sessions/$bigId/complete" -Body @{ buyer = $buyer; shipping_address = $addr } -Idem
Check "库存不足 409" $bigDone.code 409
Check "库存不足错误码" $bigDone.json.code "STOCK_NOT_ENOUGH"
Check "缺货会话仍可复用" (Call -Method GET -Path "/checkout_sessions/$bigId").json.status "in_progress"

$done = Call -Method POST -Path "/checkout_sessions/$sid/complete" -Body @{ buyer = $buyer; shipping_address = $addr } -Idem
Check "完成下单 200" $done.code 200
Check "会话状态 completed" $done.json.status "completed"
$orderNo = $done.json.order.id
Check "生成订单号" ([bool]($orderNo -like "ORD-*")) $true
Write-Host ("  订单号：" + $orderNo) -ForegroundColor DarkGray
Write-Host ("  支付链接：" + $done.json.order.permalink_url) -ForegroundColor DarkGray

$again = Call -Method POST -Path "/checkout_sessions/$sid/complete" -Body @{ buyer = $buyer; shipping_address = $addr } -Idem
Check "重复下单返回同一订单" $again.json.order.id $orderNo
Check "会话不存在 404" (Call -Method GET -Path "/checkout_sessions/cs_not_exist").code 404

Write-Host "`n=== 5. 阶段4：商家智能体 ===" -ForegroundColor Cyan
$chat = Call -Method POST -Path "/api/agent/chat" -Idem -Body @{
    session_id = "selftest"
    question   = "这个商品支持定制吗？发货要多久？"
    context    = @{ product_id = $sku; history = @() }
}
Check "智能体问答 200" $chat.code 200
Check "回答非空" ([bool]($chat.json.answer.Length -gt 5)) $true
Write-Host "  回答：" -ForegroundColor DarkGray
Write-Host ("  " + $chat.json.answer) -ForegroundColor DarkGray
Check "商品不存在 404" (Call -Method POST -Path "/api/agent/chat" -Idem -Body @{ question = "在吗"; context = @{ product_id = "SKU-999999" } }).code 404
Check "空问题 400" (Call -Method POST -Path "/api/agent/chat" -Idem -Body @{ question = ""; context = @{ product_id = $sku } }).code 400

Write-Host "`n=== 6. 幂等作用域 ===" -ForegroundColor Cyan
$key = [guid]::NewGuid().ToString()
$c1 = Call -Method POST -Path "/carts" -Idem -IdemKey $key -Body @{ line_items = @(@{ id = $sku; quantity = 1 }) }
$c2 = Call -Method POST -Path "/carts" -Idem -IdemKey $key -Body @{ line_items = @(@{ id = $sku; quantity = 2 }) }
Check "同 key 同接口返回同一结果" $c1.json.id $c2.json.id
$s1 = Call -Method POST -Path "/checkout_sessions" -Idem -IdemKey $key -Body @{ line_items = @(@{ id = $sku; quantity = 1 }) }
Check "同 key 跨接口互不干扰" ([bool]($s1.code -eq 201)) $true

Write-Host "`n=== 7. Web 端配套（混合流程） ===" -ForegroundColor Cyan
$phone = "139" + (Get-Random -Minimum 10000000 -Maximum 99999999)
$sc = Call -Method POST -Path "/api/customer/send-code" -NoAuth -Body @{ phone = $phone }
Check "发送验证码 200" $sc.code 200
$code = $sc.json.data.code
Check "返回 6 位验证码" ([bool](("$code").Length -eq 6)) $true
$lg = Call -Method POST -Path "/api/customer/login-by-phone" -NoAuth -Body @{ phone = $phone; code = $code }
Check "手机号登录 200" $lg.code 200
$webToken = $lg.json.data.token
Check "返回登录令牌" ([bool]($webToken.Length -gt 10)) $true

# 智能体侧购物车 → Web 购物车
$agentCart = Call -Method POST -Path "/carts" -Idem -Body @{ line_items = @(@{ id = $sku; quantity = 1 }); buyer = @{ name = "自测顾客"; phone = $phone } }
$sync = Call -Method POST -Path "/api/customer/cart/sync-from-agent" -Headers @{ "X-Token" = $webToken } -Body @{ cartId = $agentCart.json.id }
Check "同步智能体购物车 200" $sync.code 200
Check "Web 购物车出现该商品" ([bool]($sync.json.data.Count -ge 1)) $true
if ($sync.json.data.Count -ge 1) {
    Write-Host ("  已同步商品：" + $sync.json.data[0].name + " × " + $sync.json.data[0].quantity) -ForegroundColor DarkGray
}
Check "未登录同步被拒绝 401" (Call -Method POST -Path "/api/customer/cart/sync-from-agent" -Body @{ cartId = $agentCart.json.id }).code 401

Write-Host "`n==============================" -ForegroundColor Cyan
Write-Host ("通过 {0} 项，失败 {1} 项" -f $script:pass, $script:fail) -ForegroundColor $(if ($script:fail -eq 0) { "Green" } else { "Red" })
if ($script:fail -gt 0) { exit 1 }
