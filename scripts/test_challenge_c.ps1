# 挑战需求 C 接口联调脚本（支付 / 配送 / 售后）
# 前置：后端已在 http://localhost:8080 启动（H2 内存库，数据自动初始化）
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080/api'

function Req($method, $path, $body, $token) {
  $headers = @{}
  if ($token) { $headers['X-Token'] = $token }
  $params = @{ Uri = "$base$path"; Method = $method; Headers = $headers; TimeoutSec = 20 }
  if ($null -ne $body) {
    $params['ContentType'] = 'application/json'
    $params['Body'] = ($body | ConvertTo-Json -Depth 6)
  }
  $res = Invoke-RestMethod @params
  if ($res.code -ne 0) { throw "API ERROR $path : $($res.message)" }
  return $res.data
}

Write-Host '== 1. customer login / addresses =='
$customerToken = (Req POST '/customer/login' @{ username = 'buyer1'; password = '123456' }).token
$addresses = Req GET '/customer/addresses' $null $customerToken
$defaultAddress = $addresses | Where-Object { $_.defaultFlag } | Select-Object -First 1
Write-Host ("addresses={0}, default={1} {2}" -f $addresses.Count, $defaultAddress.receiverName, $defaultAddress.address)

Write-Host '== 2. add to cart & checkout =='
$cart = Req POST '/customer/cart' @{ productId = 1; quantity = 1 } $customerToken
$order = Req POST '/customer/cart/checkout' @{
  itemIds = @($cart.id)
  buyerName = $defaultAddress.receiverName
  buyerPhone = $defaultAddress.phone
  address = $defaultAddress.address
  remark = 'challenge C smoke test'
  addressId = $defaultAddress.id
} $customerToken
Write-Host ("order={0} status={1} amount={2} address={3}" -f $order.orderNo, $order.status, $order.totalAmount, $order.address)

Write-Host '== 3. pay online (alipay) =='
$channels = Req GET '/customer/payments/channels' $null $customerToken
Write-Host ("channels=" + (($channels | ForEach-Object { $_.label }) -join ','))
$payment = Req POST "/customer/payments/orders/$($order.id)/pay" @{ channel = 'ALIPAY' } $customerToken
Write-Host ("payment={0} channel={1} status={2} tradeNo={3}" -f $payment.paymentNo, $payment.channelLabel, $payment.statusLabel, $payment.tradeNo)

Write-Host '== 4. seller confirm / prepare / ship =='
$sellerToken = (Req POST '/seller/login' @{ username = 'admin'; password = 'admin123' }).token
$null = Req POST "/seller/orders/$($order.id)/confirm" $null $sellerToken
$null = Req POST "/seller/orders/$($order.id)/prepare" $null $sellerToken
$shipped = Req POST "/seller/orders/$($order.id)/ship" @{ company = 'SF'; trackingNo = 'SF1234567890123' } $sellerToken
Write-Host ("shipped status={0} company={1} trackingNo={2}" -f $shipped.statusLabel, $shipped.logisticsCompanyLabel, $shipped.trackingNo)

Write-Host '== 5. logistics trace (customer) =='
$logistics = Req GET "/customer/orders/$($order.id)/logistics" $null $customerToken
Write-Host ("logistics status={0} traces={1}" -f $logistics.statusLabel, $logistics.traces.Count)

Write-Host '== 6. complete order =='
$completed = Req POST "/seller/orders/$($order.id)/complete" $null $sellerToken
Write-Host ("status={0} completedAt={1}" -f $completed.statusLabel, $completed.completedAt)

Write-Host '== 7. after-sale apply (single item) =='
$afterSale = Req POST '/customer/after-sales' @{
  orderId = $order.id
  orderItemId = $completed.items[0].id
  type = 'REFUND'
  quantity = 1
  title = 'Cup has a chip on the rim'
  description = 'The mug arrived with a chip, please refund.'
  images = ''
} $customerToken
Write-Host ("afterSale={0} status={1} item={2}" -f $afterSale.requestNo, $afterSale.statusLabel, $afterSale.productName)

Write-Host '== 8. seller reply & resolve (refund) =='
$replied = Req POST "/seller/after-sales/$($afterSale.id)/reply" @{ content = 'Called customer, refund approved.' } $sellerToken
Write-Host ("reply status={0}" -f $replied.statusLabel)
$resolved = Req POST "/seller/after-sales/$($afterSale.id)/resolve" @{ resultType = 'REFUND'; remark = 'Refunded to Alipay.' } $sellerToken
Write-Host ("resolve status={0} result={1}" -f $resolved.statusLabel, $resolved.resultTypeLabel)

Write-Host '== 9. verify payment refunded =='
$paymentAfter = Req GET "/customer/payments/orders/$($order.id)" $null $customerToken
Write-Host ("payment status={0} refundedAt={1} remark={2}" -f $paymentAfter.statusLabel, $paymentAfter.refundedAt, $paymentAfter.refundRemark)

Write-Host '== 10. lists =='
$myAfterSales = Req GET '/customer/after-sales' $null $customerToken
$sellerAfterSales = Req GET '/seller/after-sales?page=0&size=10' $null $sellerToken
$payments = Req GET '/seller/payments?page=0&size=10' $null $sellerToken
Write-Host ("customer after-sales={0}, seller after-sales total={1}, payments total={2}" -f $myAfterSales.Count, $sellerAfterSales.totalElements, $payments.totalElements)

Write-Host '== 11. negative checks =='
$cart2 = Req POST '/customer/cart' @{ productId = 2; quantity = 1 } $customerToken
$order2 = Req POST '/customer/cart/checkout' @{
  itemIds = @($cart2.id)
  buyerName = 'Tester'
  buyerPhone = '13800000001'
  address = 'test address'
  remark = 'negative check'
} $customerToken
$rejected = $false
try { $null = Req POST "/seller/orders/$($order2.id)/confirm" $null $sellerToken } catch { $rejected = $true }
if (-not $rejected) { throw 'unpaid order should NOT be confirmed' }
Write-Host 'unpaid order confirm rejected: OK'

$null = Req POST "/customer/payments/orders/$($order2.id)/pay" @{ channel = 'WECHAT' } $customerToken
$rejected = $false
try { $null = Req POST "/customer/payments/orders/$($order2.id)/pay" @{ channel = 'ALIPAY' } $customerToken } catch { $rejected = $true }
if (-not $rejected) { throw 'duplicate payment should be rejected' }
Write-Host 'duplicate payment rejected: OK'

$canceled = Req POST "/customer/orders/$($order2.id)/cancel" @{ reason = 'change mind' } $customerToken
$payment2 = Req GET "/customer/payments/orders/$($order2.id)" $null $customerToken
if ($payment2.status -ne 'REFUNDED') { throw 'payment should be refunded after cancel' }
Write-Host ("cancel paid order -> order={0}, payment={1}, refundedAt={2}" -f $canceled.statusLabel, $payment2.statusLabel, $payment2.refundedAt)

$rejected = $false
try { $null = Req POST "/seller/orders/$($order2.id)/ship" @{ company = 'SF'; trackingNo = 'SHORT' } $sellerToken } catch { $rejected = $true }
if (-not $rejected) { throw 'invalid tracking number should be rejected' }
Write-Host 'invalid tracking number rejected: OK'

Write-Host 'ALL CHECKS PASSED'
