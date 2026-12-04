$ErrorActionPreference = "Stop"

if (Test-Path out) {
    Remove-Item -Recurse -Force out
}
New-Item -ItemType Directory out | Out-Null

$files = Get-ChildItem -Recurse -Filter *.java -Path src | ForEach-Object { $_.FullName }
if (-not $files) {
    Write-Error "src 下没有找到 .java 文件"
}

javac --release 21 -encoding UTF-8 -d out $files
if ($LASTEXITCODE -ne 0) {
    Write-Error "编译失败"
}
Write-Host "编译完成 -> out/" -ForegroundColor Green
