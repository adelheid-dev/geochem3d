# Publica o GeoChem3D no GitHub (Windows). Uso: .\scripts\publicar-github.ps1 -Usuario <usuario> [-Visibilidade public|private]
# Pode ser rodado de novo sem problemas: reaproveita o repositório e o remote se já existirem.
param([Parameter(Mandatory=$true)][string]$Usuario, [string]$Visibilidade = "public")
Set-Location (Join-Path $PSScriptRoot "..")
$url = "https://github.com/$Usuario/geochem3d.git"
git branch -M main

if (Get-Command gh -ErrorAction SilentlyContinue) {
  gh repo view "$Usuario/geochem3d" *> $null
  if ($LASTEXITCODE -ne 0) {
    gh repo create "$Usuario/geochem3d" "--$Visibilidade" `
       --description "Simulação geoquímica e geopolítica 3D (Java + Three.js)"
    if ($LASTEXITCODE -ne 0) { Write-Error "Falha ao criar o repositório."; exit 1 }
  } else {
    Write-Host "Repositório $Usuario/geochem3d já existe; só vou enviar o código."
  }
} else {
  Read-Host "GitHub CLI não encontrado: crie o repositório vazio 'geochem3d' em https://github.com/new e pressione Enter"
}

# Cria ou atualiza o remote 'origin'
git remote get-url origin *> $null
if ($LASTEXITCODE -eq 0) { git remote set-url origin $url } else { git remote add origin $url }

git push -u origin main
if ($LASTEXITCODE -eq 0) { Write-Host "`nPublicado: https://github.com/$Usuario/geochem3d" }
