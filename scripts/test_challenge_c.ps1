# 挑战需求 C 接口联调脚本（C.1 支付 / C.2 配送 / C.3 售后）
# 前置：后端已启动（H2 内存库，数据自动初始化）
# 用法：powershell -ExecutionPolicy Bypass -File scripts\test_challenge_c.ps1
#       powershell -ExecutionPolicy Bypass -File scripts\test_challenge_c.ps1 -base http://localhost:8081/api
param([string]$base = 'http://localhost:8080/api')
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Net.Http
$script:http = New-Object System.Net.Http.HttpClient
$script:http.Timeout = [TimeSpan]::FromSeconds(20)
$script:passed = 0
$script:failed = 0

function Assert($condition, $message) {
  if ($condition) {
    $script:passed++
    Write-Host ("  [PASS] " + $message)
  } else {
    $script:failed++
    Write-Host ("  [FAIL] " + $message)
  }
}

function Req($method, $path, $body, $token) {
  $request = New-Object System.Net.Http.HttpRequestMessage((New-Object System.Net.Http.HttpMethod($method)), "$base$path")
  if ($token) { $request.Headers.Add('X-Token', $token) }
  if ($null -ne $body) {
    $json = $body | ConvertTo-Json -Depth 6
    $request.Content = New-Object System.Net.Http.StringContent($json, [System.Text.Encoding]::UTF8, 'application/json')
  }
  $response = $null
  try {
    $response = $script:http.SendAsync($request).GetAwaiter().GetResult()
    $text = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    if (-not $response.IsSuccessStatusCode) {
      throw "HTTP ERROR $method $path : $([int]$response.StatusCode) $text"
    }
    $res = $text | ConvertFrom-Json
  } finally {
    if ($null -ne $response) { $response.Dispose() }
    $request.Dispose()
  }
  if ($null -eq $res) { throw "EMPTY RESPONSE $method $path" }
  if ($res.code -ne 0) { throw "API ERROR $method $path : $($res.message)" }
  return $res.data
}

function ExpectFail($method, $path, $body, $token, $label) {
  $rejected = $false
  try { $null = Req $method $path $body $token }
  catch {
    $rejected = $true
    Write-Host ("        rejected: " + $_.Exception.Message)
  }
  Assert $rejected $label
}

Write-Host '== 1. customer login / address book =='
$customerToken = (Req POST '/customer/login' @{ username = 'buyer1'; password = '123456' } $null).token
Assert ($customerToken) 'buyer1 login returns token'
$addresses = @(Req GET '/customer/addresses' $null $customerToken)
$defaultAddress = $addresses | Where-Object { $_.isDefault } | Select-Object -First 1
Assert ($addresses.Count -ge 1 -and $null -ne $defaultAddress) 'address book has one default address'
Write-Host ("       addresses={0}, default={1} / {2}" -f $addresses.Count, $defaultAddress.receiverName, $defaultAddress.fullAddress)

Write-Host '== 2. add to cart & checkout with address book =='
$cart = Req POST '/customer/cart' @{ productId = 1; quantity = 1 } $customerToken
$order = Req POST '/customer/cart/checkout' @{
  itemIds = @($cart.id)
  addressId = $defaultAddress.id
  remark = 'challenge C smoke test'
} $customerToken
Assert ($order.status -eq 'PLACED') 'checkout creates PLACED order'
Assert ($order.address -eq $defaultAddress.fullAddress) 'order address comes from address book'
Assert ($order.totalAmount -eq 199) 'order total is 199.00'
Write-Host ("       order={0} status={1} amount={2}" -f $order.orderNo, $order.status, $order.totalAmount)

Write-Host '== 3. create payment & mock confirm (ALIPAY) =='
$payment = Req POST '/customer/payments' @{ orderId = $order.id; channel = 'ALIPAY' } $customerToken
Assert ($payment.status -eq 'CREATED' -and $payment.mock -eq $true) 'create payment: CREATED on mock gateway'
Assert ($payment.channel -eq 'ALIPAY') 'payment channel is ALIPAY'
$orderPending = Req GET "/customer/orders/$($order.id)" $null $customerToken
Assert ($orderPending.status -eq 'PENDING_PAY') 'order turns PENDING_PAY after payment created'
$paid = Req POST "/customer/payments/$($payment.paymentNo)/confirm" $null $customerToken
Assert ($paid.status -eq 'SUCCESS' -and -not [string]::IsNullOrEmpty($paid.tradeNo)) 'mock confirm: payment SUCCESS with tradeNo'
$orderPaid = Req GET "/customer/orders/$($order.id)" $null $customerToken
Assert ($orderPaid.status -eq 'PAID' -and $orderPaid.payChannel -eq 'ALIPAY') 'order turns PAID with payChannel=ALIPAY'
Write-Host ("       payment={0} tradeNo={1} orderStatus={2}" -f $paid.paymentNo, $paid.tradeNo, $orderPaid.status)

Write-Host '== 4. seller confirm / prepare / ship =='
$sellerToken = (Req POST '/seller/login' @{ username = 'admin'; password = 'admin123' } $null).token
Assert ($sellerToken) 'seller login returns token'
$confirmed = Req POST "/seller/orders/$($order.id)/confirm" $null $sellerToken
Assert ($confirmed.status -eq 'CONFIRMED') 'order CONFIRMED'
$prepared = Req POST "/seller/orders/$($order.id)/prepare" $null $sellerToken
Assert ($prepared.status -eq 'PREPARED') 'order PREPARED'
$shipped = Req POST "/seller/orders/$($order.id)/ship" @{ expressCompany = 'SF'; trackingNo = 'SF1234567890123' } $sellerToken
Assert ($shipped.status -eq 'SHIPPED') 'order SHIPPED'
Assert ($shipped.shipping.expressCompany -eq 'SF' -and $shipped.shipping.trackingNo -eq 'SF1234567890123') 'carrier and tracking no saved on order'
Write-Host ("       shipped status={0} carrier={1} trackingNo={2}" -f $shipped.status, $shipped.shipping.expressCompanyLabel, $shipped.shipping.trackingNo)

Write-Host '== 5. logistics trace (customer) =='
$logistics = Req GET "/customer/orders/$($order.id)/logistics" $null $customerToken
Assert ($logistics.status -eq 'COLLECTED' -and $logistics.traces.Count -eq 1) 'logistics starts at COLLECTED with 1 trace'
1..3 | ForEach-Object { $null = Req POST "/seller/orders/$($order.id)/logistics/advance" $null $sellerToken }
$logisticsEnd = Req GET "/customer/orders/$($order.id)/logistics" $null $customerToken
Assert ($logisticsEnd.status -eq 'SIGNED' -and $logisticsEnd.traces.Count -eq 4) 'logistics advances to SIGNED with 4 traces'
Assert ($null -ne $logisticsEnd.signedAt) 'signedAt recorded when logistics SIGNED'
Write-Host ("       logistics status={0} traces={1}" -f $logisticsEnd.status, $logisticsEnd.traces.Count)

Write-Host '== 6. complete order =='
$completed = Req POST "/seller/orders/$($order.id)/complete" $null $sellerToken
Assert ($completed.status -eq 'COMPLETED' -and $null -ne $completed.completedAt) 'order COMPLETED with completedAt'
Write-Host ("       status={0} completedAt={1}" -f $completed.status, $completed.completedAt)

Write-Host '== 7. after-sale apply (single item, REFUND_ONLY) =='
$afterSale = Req POST '/customer/after-sales' @{
  orderItemId = $completed.items[0].id
  type = 'REFUND_ONLY'
  title = 'Wallet stitching loose'
  description = 'Stitching came loose after one day, please refund.'
  images = @()
} $customerToken
Assert ($afterSale.afterSaleNo -like 'AS*' -and $afterSale.status -eq 'PENDING') 'after-sale created PENDING with AS number'
Assert ($afterSale.orderItemId -eq $completed.items[0].id -and $afterSale.itemAmount -eq 199) 'after-sale bound to single order item'
Write-Host ("       afterSale={0} status={1} item={2}" -f $afterSale.afterSaleNo, $afterSale.status, $afterSale.productName)

Write-Host '== 8. seller reply & resolve (REFUND_ONLY) =='
$replied = Req POST "/seller/after-sales/$($afterSale.id)/reply" @{ content = 'Called customer, refund approved.' } $sellerToken
Assert ($replied.status -eq 'NEGOTIATING') 'seller reply moves after-sale to NEGOTIATING'
$resolved = Req POST "/seller/after-sales/$($afterSale.id)/resolve" @{
  result = 'REFUND_ONLY'
  refundAmount = 199.00
  reply = 'Refunded to Alipay.'
} $sellerToken
Assert ($resolved.status -eq 'COMPLETED' -and $resolved.result -eq 'REFUND_ONLY') 'resolve REFUND_ONLY completes after-sale'
Assert ($null -ne $resolved.refund -and $resolved.refund.refundNo -like 'RF*' -and $resolved.refund.amount -eq 199) 'refund record created with amount 199.00'
Write-Host ("       resolve status={0} result={1} refund={2}" -f $resolved.status, $resolved.result, $resolved.refund.refundNo)

Write-Host '== 9. verify payment refunded =='
$paymentAfter = Req GET "/customer/payments/$($payment.paymentNo)" $null $customerToken
Assert ($paymentAfter.status -eq 'REFUNDED') 'full after-sale refund marks payment REFUNDED'
Assert ($paymentAfter.failReason -like "*$($afterSale.afterSaleNo)*") 'payment refund remark contains after-sale no'
Write-Host ("       payment status={0} remark={1}" -f $paymentAfter.statusLabel, $paymentAfter.failReason)

Write-Host '== 10. lists =='
$myAfterSales = @(Req GET '/customer/after-sales' $null $customerToken)
$sellerAfterSales = Req GET '/seller/after-sales?page=0&size=10' $null $sellerToken
$orderPayments = @(Req GET "/seller/orders/$($order.id)/payments" $null $sellerToken)
Assert ($myAfterSales.Count -ge 1 -and $sellerAfterSales.totalElements -ge 1) 'after-sale visible on both customer and seller lists'
Assert ($orderPayments.Count -eq 1 -and $orderPayments[0].status -eq 'REFUNDED') 'seller order payments show REFUNDED'
Write-Host ("       customer after-sales={0}, seller total={1}, order payments={2}" -f $myAfterSales.Count, $sellerAfterSales.totalElements, $orderPayments.Count)

Write-Host '== 11. negative checks & cancel refund =='
$cart2 = Req POST '/customer/cart' @{ productId = 2; quantity = 1 } $customerToken
$order2 = Req POST '/customer/cart/checkout' @{
  itemIds = @($cart2.id)
  buyerName = 'buyer1'
  buyerPhone = '13800000001'
  address = $defaultAddress.fullAddress
  remark = 'negative check'
} $customerToken
ExpectFail POST "/seller/orders/$($order2.id)/confirm" $null $sellerToken 'unpaid order cannot be confirmed'
$pay2 = Req POST '/customer/payments' @{ orderId = $order2.id; channel = 'WECHAT' } $customerToken
$paid2 = Req POST "/customer/payments/$($pay2.paymentNo)/confirm" $null $customerToken
Assert ($paid2.status -eq 'SUCCESS' -and $paid2.channel -eq 'WECHAT') 'WECHAT payment succeeds'
ExpectFail POST '/customer/payments' @{ orderId = $order2.id; channel = 'ALIPAY' } $customerToken 'paid order rejects duplicate payment'
$canceled = Req POST "/customer/orders/$($order2.id)/cancel" @{ reason = 'change mind' } $customerToken
Assert ($canceled.status -eq 'CANCELED') 'paid order canceled by customer before shipping'
$pay2After = Req GET "/customer/payments/$($pay2.paymentNo)" $null $customerToken
Assert ($pay2After.status -eq 'REFUNDED') 'cancel paid order marks payment REFUNDED'
ExpectFail POST "/seller/orders/$($order2.id)/ship" @{ expressCompany = 'SF'; trackingNo = 'SF0000000000001' } $sellerToken 'canceled order cannot be shipped'
ExpectFail POST '/customer/after-sales' @{
  orderItemId = $order2.items[0].id
  type = 'REFUND_ONLY'
  title = 'Too late'
  description = 'Canceled order'
  images = @()
} $customerToken 'canceled order rejects after-sale'

Write-Host '== 12. address book default switching =='
$addr2 = Req POST '/customer/addresses' @{
  receiverName = 'Buyer Two'
  receiverPhone = '13800000002'
  region = '上海市浦东新区'
  detail = '世纪大道 100 号'
  isDefault = $false
} $customerToken
Assert (-not $addr2.isDefault) 'second address created as non-default'
$addr2Default = Req POST "/customer/addresses/$($addr2.id)/default" $null $customerToken
Assert ($addr2Default.isDefault) 'second address set as default'
$listAfterSet = @(Req GET '/customer/addresses' $null $customerToken)
$oldAddr = $listAfterSet | Where-Object { $_.id -eq $defaultAddress.id }
$defaultsAfterSet = @($listAfterSet | Where-Object { $_.isDefault })
Assert ($defaultsAfterSet.Count -eq 1 -and $defaultsAfterSet[0].id -eq $addr2.id -and -not $oldAddr.isDefault) 'only one default address after switching'
$null = Req DELETE "/customer/addresses/$($addr2.id)" $null $customerToken
$listAfterDel = @(Req GET '/customer/addresses' $null $customerToken)
$restored = $listAfterDel | Where-Object { $_.id -eq $defaultAddress.id }
Assert ($restored.isDefault) 'deleting default promotes remaining address to default'
Write-Host ("       addresses now={0}, default={1}" -f $listAfterDel.Count, $restored.receiverName)

Write-Host '== 13. partial refund on multi-item order =='
$c1 = Req POST '/customer/cart' @{ productId = 1; quantity = 1 } $customerToken
$c2 = Req POST '/customer/cart' @{ productId = 2; quantity = 1 } $customerToken
$order3 = Req POST '/customer/cart/checkout' @{
  itemIds = @($c1.id, $c2.id)
  addressId = $defaultAddress.id
  remark = 'partial refund test'
} $customerToken
Assert ($order3.items.Count -eq 2 -and $order3.totalAmount -eq 258) 'multi-item order created with total 258.00'
$pay3 = Req POST '/customer/payments' @{ orderId = $order3.id; channel = 'BANK_CARD' } $customerToken
Assert ($pay3.channel -eq 'BANK_CARD') 'BANK_CARD payment created'
$null = Req POST "/customer/payments/$($pay3.paymentNo)/confirm" $null $customerToken
$null = Req POST "/seller/orders/$($order3.id)/confirm" $null $sellerToken
$null = Req POST "/seller/orders/$($order3.id)/prepare" $null $sellerToken
$order3Shipped = Req POST "/seller/orders/$($order3.id)/ship" @{ expressCompany = 'JD' } $sellerToken
Assert ($order3Shipped.status -eq 'SHIPPED' -and $order3Shipped.shipping.trackingNo -like 'JD*') 'blank trackingNo auto-generated with carrier prefix'
$null = Req POST "/seller/orders/$($order3.id)/complete" $null $sellerToken
$itemWallet = $order3.items | Where-Object { $_.productId -eq 1 } | Select-Object -First 1
$itemMug = $order3.items | Where-Object { $_.productId -eq 2 } | Select-Object -First 1
$as3a = Req POST '/customer/after-sales' @{
  orderItemId = $itemWallet.id
  type = 'REFUND_ONLY'
  title = 'Wallet issue'
  description = 'Partial refund check for wallet'
  images = @()
} $customerToken
$null = Req POST "/seller/after-sales/$($as3a.id)/resolve" @{ result = 'REFUND_ONLY'; refundAmount = 199.00; reply = 'Partial refund approved.' } $sellerToken
$pay3a = Req GET "/customer/payments/$($pay3.paymentNo)" $null $customerToken
Assert ($pay3a.status -eq 'SUCCESS') 'partial refund keeps payment SUCCESS'
Assert ($pay3a.failReason -like '*199*' -and $pay3a.failReason -like '*258*' -and $pay3a.failReason -like '*59*') 'partial refund note records refunded and remaining amount'
$as3b = Req POST '/customer/after-sales' @{
  orderItemId = $itemMug.id
  type = 'REFUND_ONLY'
  title = 'Mug issue'
  description = 'Second partial refund check for mug'
  images = @()
} $customerToken
$null = Req POST "/seller/after-sales/$($as3b.id)/resolve" @{ result = 'REFUND_ONLY'; refundAmount = 59.00; reply = 'Refund approved.' } $sellerToken
$pay3b = Req GET "/customer/payments/$($pay3.paymentNo)" $null $customerToken
Assert ($pay3b.status -eq 'REFUNDED') 'second refund marks payment REFUNDED once fully refunded'
Write-Host ("       after first refund: {0} ({1})" -f $pay3a.status, $pay3a.failReason)
Write-Host ("       after second refund: {0} ({1})" -f $pay3b.status, $pay3b.failReason)

Write-Host ''
Write-Host ("=== {0} passed, {1} failed ===" -f $script:passed, $script:failed)
if ($script:failed -gt 0) { exit 1 }
