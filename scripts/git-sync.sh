#!/usr/bin/env bash
# GitHub 连接包装脚本（Git Bash）：按「主代理 → 环境代理 → 直连」顺序自动回退。
#
# 用法（任意 git 子命令都适用）：
#   bash scripts/git-sync.sh fetch origin
#   bash scripts/git-sync.sh push origin topic/fe-dingyuecheng
#   bash scripts/git-sync.sh pull
set -u

if [ $# -lt 1 ]; then
    echo "用法: $0 <git子命令> [参数...]" >&2
    exit 2
fi

primary_proxy='http://127.0.0.1:7897'
env_proxy="${HTTPS_PROXY:-${HTTP_PROXY:-}}"

proxies=("$primary_proxy")
if [ -n "$env_proxy" ] && [ "${env_proxy%/}" != "${primary_proxy%/}" ]; then
    proxies+=("$env_proxy")
fi
proxies+=("") # 空字符串表示直连

network_error='Failed to connect|Could not resolve host|Connection refused|Connection timed out|unable to access|SSL_ERROR|SSL_read|CONNECT tunnel|Recv failure|Connection was reset|Connection reset'

for p in "${proxies[@]}"; do
    opts=(-c http.lowSpeedLimit=1000 -c http.lowSpeedTime=15)
    if [ -n "$p" ]; then
        echo "[git-sync] 尝试：代理 $p"
        opts+=(-c "http.proxy=$p" -c "https.proxy=$p")
    else
        echo "[git-sync] 尝试：直连 GitHub"
    fi

    # 清空子进程的代理环境变量，线路只由 -c 参数决定
    out=$(env -u HTTP_PROXY -u HTTPS_PROXY -u ALL_PROXY \
               -u http_proxy -u https_proxy -u all_proxy \
               git "${opts[@]}" "$@" 2>&1)
    code=$?

    if [ $code -eq 0 ]; then
        [ -n "$out" ] && printf '%s\n' "$out"
        if [ -n "$p" ]; then echo "[git-sync] 成功：代理 $p"; else echo "[git-sync] 成功：直连"; fi
        exit 0
    fi

    if printf '%s' "$out" | grep -Eq "$network_error"; then
        echo "[git-sync] 连接失败，切换下一条线路"
        continue
    fi

    [ -n "$out" ] && printf '%s\n' "$out"
    exit $code
done

echo "[git-sync] 所有线路均无法连接 GitHub" >&2
exit 1
