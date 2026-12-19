param(
    [string] $BaseUrl = 'http://127.0.0.1:58084',
    [string] $Administrator = 'review_admin',
    [string] $AdministratorPassword = $env:LVYIN_REVIEW_ADMIN_PASSWORD
)
$ErrorActionPreference='Stop'
if (-not $AdministratorPassword) { throw '请设置 LVYIN_REVIEW_ADMIN_PASSWORD 或传入 -AdministratorPassword。' }
$apiBase="$BaseUrl/api"
$ticket=[guid]::NewGuid().ToString('N').Substring(0,10)
$password='VerifyPass_' + $ticket
function New-Client {
    return @{ Session=[Microsoft.PowerShell.Commands.WebRequestSession]::new(); Headers=@{} }
}
function Write-Api($client,$method,$path,$body,$expect=200) {
    if ($method -ne 'GET' -and $client.Headers.Count -eq 0) {
        $csrf=Invoke-RestMethod -Uri "$apiBase/auth/csrf" -WebSession $client.Session
        $client.Headers=@{ $csrf.headerName=$csrf.token }
    }
    $request=@{Uri="$apiBase$path";Method=$method;WebSession=$client.Session;SkipHttpErrorCheck=$true;TimeoutSec=12}
    if ($method -ne 'GET') { $request.Headers=$client.Headers; $request.ContentType='application/json; charset=utf-8'
        if ($null -ne $body) { $request.Body=($body | ConvertTo-Json -Depth 8 -Compress) } }
    $result=Invoke-RestMethod @request -StatusCodeVariable status
    if ($status -ne $expect) {
        throw "$method $path 应为 $expect，实际 $status。$($result | ConvertTo-Json -Depth 5 -Compress)"
    }
    if ($path -in @('/auth/login','/auth/logout') -and $status -lt 300) { $client.Headers=@{} }
    return ,$result
}
function Assert-True($condition,[string]$message) { if (-not $condition) { throw $message } }

$customer=New-Client
$merchant=New-Client
$super=Write-Api $merchant POST '/auth/login' @{username=$Administrator;password=$AdministratorPassword}
Assert-True ($super.role -eq 'SUPER_ADMIN') '验收账号须为超级管理员'
$customerName='review_' + $ticket
$null=Write-Api $customer POST '/auth/register' @{username=$customerName;password=$password;confirmPassword=$password} 201
$profile=Write-Api $customer POST '/auth/login' @{username=$customerName;password=$password}
Assert-True ($profile.role -eq 'CUSTOMER') '顾客注册角色错误'
$null=Write-Api $customer GET '/admin/orders' $null 403
$null=Write-Api $customer PUT '/customer/profile' @{nickname='验收顾客';mobile='13800000000'} 204
$null=Write-Api $customer POST '/customer/addresses' @{recipientName='课程验收';recipientMobile='13800000000';fullAddress='教学楼 101 室';defaultAddress=$true} 201
$address=(Write-Api $customer GET '/customer/addresses')[0]
Assert-True ($address.isDefault -eq 1) '默认地址未保存'

$search=Write-Api $customer GET '/catalog/products?teamType=NATIONAL&min=100&sort=priceAsc&page=1&size=12'
Assert-True ($search.total -eq 9) '球队及价格筛选结果异常'
$catalog=Write-Api $customer GET '/catalog/products'
$product=Write-Api $customer GET "/catalog/products/$($catalog.items[0].id)"
$sku=$product.skus[0]
$start=[int]$sku.stockQty
$price=[decimal]$sku.unitPrice
function Submit-Order($quantity,$expect=201,$expectedPrice=$price) {
    $null=Write-Api $customer POST '/customer/cart' @{skuId=$sku.id;quantity=$quantity} 204
    $line=(Write-Api $customer GET '/customer/cart')[0]
    $data=@{cartIds=@($line.id);addressId=$address.id;checkoutKey=[guid]::NewGuid().ToString('N');expectedAmount=$quantity*$expectedPrice;remark='如可办理，请备注号码 10'}
    $result=Write-Api $customer POST '/customer/orders' $data $expect
    return @{order=$result;request=$data;line=$line}
}

$bad=Submit-Order 1 409 ($price+1)
$afterBad=Write-Api $customer GET "/catalog/products/$($product.id)"
Assert-True ($afterBad.skus[0].stockQty -eq $start) '价格冲突后库存未回滚'
$null=Write-Api $customer DELETE "/customer/cart/$($bad.line.id)" $null 204
$first=Submit-Order 2
$id=$first.order.id
Assert-True ($first.order.totalAmount -eq 2*$price -and $first.order.items[0].quantity -eq 2) '订单金额或明细有误'
$retry=Write-Api $customer POST '/customer/orders' $first.request 201
Assert-True ($retry.id -eq $id) '重复提交生成了新订单'
$inProgress=Write-Api $customer GET "/catalog/products/$($product.id)"
Assert-True ($inProgress.skus[0].stockQty -eq $start-2) '下单未正确扣库'
$null=Write-Api $merchant DELETE "/admin/products/$($product.id)" $null 409
$null=Write-Api $customer POST "/customer/orders/$id/payments" @{} 204
$null=Write-Api $customer POST "/customer/orders/$id/payments" @{} 204
$null=Write-Api $merchant POST "/admin/orders/$id/shipment" @{logisticsCompany='演示速运';trackingNo='TEST-101'} 204
$null=Write-Api $customer POST "/customer/orders/$id/receipt" @{} 204
$complete=Write-Api $customer GET "/customer/orders/$id"
Assert-True ($complete.orderStatus -eq 'COMPLETED' -and $complete.payments.Count -eq 1) '支付或确认收货状态异常'

$pending=(Submit-Order 1).order
$null=Write-Api $customer POST "/customer/orders/$($pending.id)/cancellations" @{} 204
$cancelled=Write-Api $customer GET "/customer/orders/$($pending.id)"
Assert-True ($cancelled.orderStatus -eq 'CANCELLED') '待支付订单未取消'

$second=(Submit-Order 1).order
$null=Write-Api $customer POST "/customer/orders/$($second.id)/payments" @{} 204
$null=Write-Api $customer POST "/customer/orders/$($second.id)/cancellations" @{reason='规格选错'} 204
$withRequest=Write-Api $merchant GET "/admin/orders/$($second.id)"
$cancelId=$withRequest.cancellations[0].id
$null=Write-Api $merchant POST "/admin/orders/$($second.id)/shipment" @{logisticsCompany='演示速运';trackingNo='TEST-102'} 409
$null=Write-Api $merchant PUT "/admin/orders/$($second.id)/cancellations/$cancelId" @{approved=$false;note='测试拒绝意见'} 204
$null=Write-Api $customer POST "/customer/orders/$($second.id)/cancellations" @{reason='重新申请'} 204
$withRequest=Write-Api $merchant GET "/admin/orders/$($second.id)"
$cancelId=$withRequest.cancellations[0].id
$null=Write-Api $merchant PUT "/admin/orders/$($second.id)/cancellations/$cancelId" @{approved=$true;note='同意取消'} 204
$null=Write-Api $merchant PUT "/admin/orders/$($second.id)/cancellations/$cancelId" @{approved=$true;note='同意取消'} 204
$refunded=Write-Api $customer GET "/customer/orders/$($second.id)"
Assert-True ($refunded.orderStatus -eq 'CANCELLED' -and $refunded.paymentStatus -eq 'REFUNDED' -and $refunded.refunds.Count -eq 1) '整单退款或防重复审核异常'
$stock=Write-Api $merchant GET "/admin/stock/$($sku.id)/logs"
Assert-True ($stock[0].qtyAfter -eq $start-2) '退款后库存未恢复或恢复重复'
$reports=Write-Api $merchant GET '/admin/reports'
Assert-True ($reports.cards.salesAmount -ge 2*$price -and $reports.ranking.Count -gt 0 -and $reports.categoryShare.Count -gt 0) '统计未包含已完成订单'

$clerkName='clerk_' + $ticket
$null=Write-Api $merchant POST '/admin/accounts' @{username=$clerkName;password=$password;role='ADMIN'} 201
$clerk=New-Client
$null=Write-Api $clerk POST '/auth/login' @{username=$clerkName;password=$password}
$null=Write-Api $clerk GET '/admin/orders' $null
$null=Write-Api $clerk GET '/admin/roles' $null 403
$other=New-Client
$otherName='other_' + $ticket
$null=Write-Api $other POST '/auth/register' @{username=$otherName;password=$password;confirmPassword=$password} 201
$null=Write-Api $other POST '/auth/login' @{username=$otherName;password=$password}
$null=Write-Api $other GET "/customer/orders/$id" $null 404

Write-Output "通过：用户资料、地址、筛选、冲突回滚、重复提交、扣库、支付、发货、确认收货、未付取消、取消审核与退款、库存流水、统计、订单归属、管理员权限。"
Write-Output "完成订单：$id；退款订单：$($second.id)。"

