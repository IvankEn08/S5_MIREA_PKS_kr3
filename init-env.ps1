$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
if (Test-Path -LiteralPath $envFile) {
    Write-Host 'Файл .env уже существует. Секреты оставлены без изменений.'
    exit 0
}

$jwtSecret = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$adminPassword = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(24)) + '!A7'
$content = @"
POSTGRES_DB=concert_hall
POSTGRES_USER=concert_hall_app
POSTGRES_PASSWORD=$([Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(24)))
POSTGRES_PORT=55433
APP_PORT=8081
JWT_SECRET_BASE64=$jwtSecret
BOOTSTRAP_ADMIN_EMAIL=admin@concert-hall.local
BOOTSTRAP_ADMIN_NAME=Администратор
BOOTSTRAP_ADMIN_PASSWORD=$adminPassword
CORS_ALLOWED_ORIGINS=http://localhost:8081
COOKIE_SECURE=false
PERMANENT_DELETE_ENABLED=true
"@
Set-Content -LiteralPath $envFile -Value $content -Encoding utf8
Write-Host 'Создан локальный .env.' -ForegroundColor Green
Write-Host 'Логин администратора: admin@concert-hall.local'
Write-Host "Временный пароль: $adminPassword" -ForegroundColor Yellow
Write-Host 'После первого входа приложение попросит заменить пароль.'
