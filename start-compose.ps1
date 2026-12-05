$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot '.env'))) {
    & (Join-Path $PSScriptRoot 'init-env.ps1')
}

Push-Location $PSScriptRoot
try {
    docker compose up -d --build --wait --wait-timeout 240
    if ($LASTEXITCODE -ne 0) { throw 'Не удалось запустить Docker Compose.' }
    Write-Host 'Приложение доступно: http://localhost:8081/' -ForegroundColor Green
    Write-Host 'Swagger: http://localhost:8081/swagger-ui.html'
    Write-Host 'Проверка backend: http://localhost:8081/actuator/health'
} finally {
    Pop-Location
}
