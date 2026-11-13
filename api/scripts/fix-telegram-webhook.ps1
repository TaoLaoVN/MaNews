# Dang ky lai webhook Telegram KEM chuoi bi mat, va kiem tra chat ID cua admin.
# Chay:  powershell -NoProfile -ExecutionPolicy Bypass -File D:\MaNews\api\scripts\fix-telegram-webhook.ps1
# Token bot duoc hoi khi chay (an khi go, khong in ra man hinh) va cat vao Worker nhu mot secret. File nay khong chua bi mat.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$workerUrl = 'https://manews-api.mahung09-12.workers.dev/telegram/webhook'

Write-Host '=== 1/5 Tao chuoi bi mat moi va cat vao Worker ==='
$secret = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 40 | ForEach-Object { [char]$_ })
$secret | npx wrangler secret put TELEGRAM_WEBHOOK_SECRET
if ($LASTEXITCODE -ne 0) { throw 'Khong cat duoc chuoi bi mat vao Worker' }

Write-Host ''
Write-Host '=== 2/5 Nhap token bot ==='
$secureToken = Read-Host 'Dan TOKEN cua bot (tu BotFather) roi nhan Enter (se bi an khi go)' -AsSecureString
$token = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureToken))
if (-not $token) { throw 'Chua nhap token' }
$api = "https://api.telegram.org/bot$token"
$me = Invoke-RestMethod -Uri "$api/getMe"
Write-Host ('Bot: @' + $me.result.username)
Write-Host 'Cat token vao Worker (de Worker gui bao cao sang va canh bao chu dong)...'
$token | npx wrangler secret put TELEGRAM_BOT_TOKEN
if ($LASTEXITCODE -ne 0) { throw 'Khong cat duoc token vao Worker' }

Write-Host ''
Write-Host '=== 3/5 Tam go webhook de doc tin nhan cho (tim chat ID cua ban) ==='
$null = Invoke-RestMethod -Method Post -Uri "$api/deleteWebhook" -Body @{ drop_pending_updates = 'false' }
$updates = Invoke-RestMethod -Uri "$api/getUpdates"
$chats = @{}
foreach ($u in $updates.result) {
  if ($u.message -and $u.message.chat) { $chats[[string]$u.message.chat.id] = $u.message.chat }
}
if ($chats.Count -eq 0) {
  Write-Host 'Khong thay tin nhan nao gui cho bot. Hay nhan /start cho bot trong Telegram roi chay lai script nay.'
  Write-Host 'Van tiep tuc dang ky webhook, giu nguyen chat ID da cat truoc do.'
} elseif ($chats.Count -eq 1) {
  $id = @($chats.Keys)[0]
  $c = $chats[$id]
  Write-Host ('Tim thay 1 cuoc tro chuyen: chat ID = ' + $id + '  (' + $c.first_name + ' ' + $c.username + ', loai ' + $c.type + ')')
  $yes = Read-Host 'Day la TAI KHOAN CUA BAN, dung lam admin? (y/n)'
  if ($yes -eq 'y') {
    $id | npx wrangler secret put TELEGRAM_ADMIN_CHAT_ID
    if ($LASTEXITCODE -ne 0) { throw 'Khong cat duoc chat ID vao Worker' }
    $null = Invoke-RestMethod -Method Post -Uri "$api/sendMessage" -Body @{ chat_id = $id; text = 'MaNews: bot da san sang gui bao cao sang (07:00) va canh bao khi he thong ngung nap bai.' }
    Write-Host 'Da gui thu 1 tin nhan chu dong cho ban trong Telegram.'
  } else {
    Write-Host 'Bo qua, giu nguyen chat ID cu.'
  }
} else {
  Write-Host ('Co ' + $chats.Count + ' cuoc tro chuyen khac nhau nhan tin cho bot:')
  foreach ($k in $chats.Keys) { Write-Host ('  ' + $k + '  ' + $chats[$k].first_name + ' ' + $chats[$k].username) }
  Write-Host 'Khong tu chon duoc. Hay tu cat chat ID dung bang: npx wrangler secret put TELEGRAM_ADMIN_CHAT_ID'
}

Write-Host ''
Write-Host '=== 4/5 Dang ky webhook KEM chuoi bi mat ==='
$body = @{ url = $workerUrl; secret_token = $secret; allowed_updates = '["message"]'; drop_pending_updates = 'true' }
$r = Invoke-RestMethod -Method Post -Uri "$api/setWebhook" -Body $body
Write-Host ('setWebhook: ok=' + $r.ok + ' | ' + $r.description)

Write-Host ''
Write-Host '=== 5/5 Kiem tra lai ==='
$i = (Invoke-RestMethod -Uri "$api/getWebhookInfo").result
Write-Host ('url               : ' + $i.url)
Write-Host ('co secret_token?  : (Telegram khong cho xem) - da gui kem khi dang ky')
Write-Host ('tin cho xu ly     : ' + $i.pending_update_count)
Write-Host ('loi gan nhat      : ' + $i.last_error_message)

$token = $null; $secret = $null; $api = $null
Write-Host ''
Write-Host 'XONG. Hay nhan /menu cho bot trong Telegram: ban phim lenh nhanh va menu lenh se hien ra.'
