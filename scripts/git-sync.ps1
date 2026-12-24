# GitHub 连接包装脚本：按「主代理 → 环境代理 → 直连」顺序自动回退。
#
# 用法（任意 git 子命令都适用）：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/git-sync.ps1 fetch origin
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/git-sync.ps1 push origin topic/fe-dingyuecheng
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/git-sync.ps1 pull
#
# 说明：git 自身不支持多代理自动切换，因此用本脚本逐条线路尝试；
# 只有出现网络类错误时才切换下一条，业务错误（冲突、权限、分支保护等）原样返回。

param(
    [Parameter(Mandatory = $true, Position = 0)][string]$GitCommand,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$GitArguments
)

$ErrorActionPreference = 'Continue'

$envProxy = $null
if ($env:HTTPS_PROXY) { $envProxy = $env:HTTPS_PROXY }
elseif ($env:HTTP_PROXY) { $envProxy = $env:HTTP_PROXY }

$primaryProxy = 'http://127.0.0.1:7897'

$candidates = New-Object System.Collections.ArrayList
[void]$candidates.Add(@{ Name = "主代理 $primaryProxy"; Proxy = $primaryProxy })
if ($envProxy -and $envProxy.TrimEnd('/') -ne $primaryProxy.TrimEnd('/')) {
    [void]$candidates.Add(@{ Name = "环境代理 $envProxy"; Proxy = $envProxy })
}
[void]$candidates.Add(@{ Name = '直连 GitHub'; Proxy = $null })

# 清空当前进程的代理环境变量，确保线路只由 -c 参数决定（直连时才能真正绕过代理）
$env:HTTP_PROXY = $null
$env:HTTPS_PROXY = $null
$env:ALL_PROXY = $null
$env:http_proxy = $null
$env:https_proxy = $null
$env:all_proxy = $null

$networkError = 'Failed to connect|Could not resolve host|Connection refused|Connection timed out|unable to access|SSL_ERROR|SSL_read|CONNECT tunnel|Recv failure|Connection was reset|Connection reset'

foreach ($route in $candidates) {
    $gitArgs = @('-c', 'http.lowSpeedLimit=1000', '-c', 'http.lowSpeedTime=15')
    if ($route.Proxy) {
        $gitArgs += @('-c', "http.proxy=$($route.Proxy)", '-c', "https.proxy=$($route.Proxy)")
    }
    $gitArgs += @($GitCommand)
    if ($GitArguments) { $gitArgs += $GitArguments }

    Write-Host "[git-sync] 尝试：$($route.Name)"
    $output = & git @gitArgs 2>&1
    $code = $LASTEXITCODE

    if ($code -eq 0) {
        $output | ForEach-Object { Write-Host $_ }
        Write-Host "[git-sync] 成功：$($route.Name)"
        exit 0
    }

    $text = ($output | Out-String)
    if ($text -match $networkError) {
        Write-Host '[git-sync] 连接失败，切换下一条线路'
        continue
    }

    # 非网络错误：原样输出结果，不再重试
    $output | ForEach-Object { Write-Host $_ }
    exit $code
}

Write-Host '[git-sync] 所有线路均无法连接 GitHub'
exit 1
