# Publica o GeoChem3D no GitHub (Windows). Uso: .\scripts\publicar-github.ps1 -Usuario <usuario> [-Visibilidade public|private]
param([Parameter(Mandatory=$true)][string]$Usuario, [string]$Visibilidade = "public")
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
git branch -M main
if (Get-Command gh -ErrorAction SilentlyContinue) {
  gh repo create "$Usuario/geochem3d" "--$Visibilidade" --source . --remote origin --push `
     --description "Simulação geoquímica e geopolítica 3D (Java + Three.js)"
} else {
  Read-Host "GitHub CLI não encontrado: crie o repositório vazio 'geochem3d' em https://github.com/new e pressione Enter"
  git remote add origin "https://github.com/$Usuario/geochem3d.git" 2>$null
  git push -u origin main
}
