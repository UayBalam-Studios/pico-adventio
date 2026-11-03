# Rebuilds TechnomancerDev's Adventio workspace on Windows from a fresh clone (CLAUDE.md, "Restoring the workspace").
# Nothing here is read by the app, the build, the content editor or sergio-nnz's setup: it only writes files outside
# the repo. It never runs `pico-cli setup` (CLAUDE.md, "Working together").
#
#   git clone https://github.com/UayBalam-Studios/pico-adventio.git <workspace>\Repo\pico-adventio
#   powershell -ExecutionPolicy Bypass -File <workspace>\Repo\pico-adventio\tools\workspace\setup_workspace.ps1
param(
    [string]$Repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path,
    [string]$Workspace = '',
    [int]$BlenderPort = 9877,
    [string]$BlenderPath = 'C:\Program Files\Blender Foundation\Blender 5.2\blender.exe',
    [string]$Python = 'python3.11'
)
$ErrorActionPreference = 'Stop'
if (-not $Workspace) { $Workspace = (Resolve-Path (Join-Path $Repo '..\..')).Path }
$utf8 = New-Object System.Text.UTF8Encoding $false  # Claude Code's JSON reader rejects a BOM

# Writes LF text without a BOM. A different file already there is kept as <name>.bak.
function Write-Text([string]$Path, [string]$Text) {
    $Text = $Text.Replace("`r`n", "`n").TrimEnd("`n") + "`n"
    New-Item -ItemType Directory -Force (Split-Path $Path) | Out-Null
    if (Test-Path $Path) {
        if ([System.IO.File]::ReadAllText($Path).Replace("`r`n", "`n") -eq $Text) { Write-Host "unchanged $Path"; return }
        Copy-Item $Path "$Path.bak" -Force
        Write-Host "kept the old file as $Path.bak"
    }
    [System.IO.File]::WriteAllText($Path, $Text, $utf8)
    Write-Host "wrote $Path"
}

function Json([string]$Text) { $Text.Replace('\', '\\') }

# 1. CLAUDE.md: the workspace shares the repo's CLAUDE.md, so sessions started in the workspace load it.
$root = $Workspace.TrimEnd('\') + '\'
$repoRef = if ($Repo.StartsWith($root, [StringComparison]::OrdinalIgnoreCase)) { $Repo.Substring($root.Length) } else { $Repo }
Write-Text (Join-Path $Workspace 'CLAUDE.md') @"
@$($repoRef.Replace('\', '/'))/CLAUDE.md
"@

# 2. .mcp.json: only Blender, on Adventio's own port. uvx is pinned to Python 3.14: unpinned, from the Claude app's
#    shells it picks a broken Python in the app's private AppData. No PICO servers: there's no PICO setup here.
Write-Text (Join-Path $Workspace '.mcp.json') @"
{
  "mcpServers": {
    "blender": {
      "command": "uvx",
      "args": [
        "--python",
        "3.14",
        "--from",
        "git+https://projects.blender.org/lab/blender_mcp.git@v1.0.3#subdirectory=mcp",
        "blender-mcp"
      ],
      "env": {
        "BLENDER_PATH": "$(Json $BlenderPath)",
        "BLENDER_MCP_PORT": "$BlenderPort"
      },
      "startup_timeout_sec": 120
    }
  }
}
"@

# 3. .claude\launch.json: the repo's own launch.json has relative paths, which resolve against the session's folder,
#    so the workspace gets a copy with absolute ones. 8767 is a second content editor for when 8766 is taken.
$pyCmd = Get-Command $Python -ErrorAction SilentlyContinue
$py = if ($pyCmd) { $pyCmd.Source } else { Write-Warning "$Python isn't on PATH; launch.json names it as is"; $Python }
$serve = Json (Join-Path $Repo 'tools\content_editor\serve.py')
$mockups = Json (Join-Path $Repo 'docs\ui\mockups')
$pyJson = Json $py
Write-Text (Join-Path $Workspace '.claude\launch.json') @"
{
  "version": "0.0.1",
  "configurations": [
    {
      "name": "content-editor",
      "runtimeExecutable": "$pyJson",
      "runtimeArgs": ["-I", "-B", "$serve", "--no-browser", "--strict-port", "--port", "8766"],
      "port": 8766
    },
    {
      "name": "content-editor-8767",
      "runtimeExecutable": "$pyJson",
      "runtimeArgs": ["-I", "-B", "$serve", "--no-browser", "--strict-port", "--port", "8767"],
      "port": 8767
    },
    {
      "name": "ui-mockups",
      "runtimeExecutable": "$pyJson",
      "runtimeArgs": ["-I", "-B", "-m", "http.server", "8777", "--bind", "127.0.0.1", "--directory", "$mockups"],
      "port": 8777
    }
  ]
}
"@

# 4. The tools the workspace uses. Missing ones are only reported: installing is the human's call (CLAUDE.md, Rules).
Write-Host ''
$checks = [ordered]@{
    'Git LFS'          = { & git lfs version 2>$null }
    $Python            = { $pyCmd }
    'uvx'              = { Get-Command uvx -ErrorAction SilentlyContinue }
    'Python 3.14 (uv)' = { if (Get-Command uv -ErrorAction SilentlyContinue) { & uv python find 3.14 2>$null } }
    'Blender'          = { Test-Path $BlenderPath }
    'JDK 21'           = { Test-Path 'C:\Program Files\Java\jdk-21\bin\java.exe' }
    'Android SDK'      = { Test-Path (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }
    'pico-cli'         = { Get-Command pico-cli -ErrorAction SilentlyContinue }
    'ffmpeg'           = { Get-Command ffmpeg -ErrorAction SilentlyContinue }
}
foreach ($name in $checks.Keys) {
    $found = try { & $checks[$name] } catch { $null }
    if ($found) { Write-Host "  ok       $name" } else { Write-Host "  missing  $name" }
}

Write-Host ''
Write-Host 'Next:'
Write-Host "  Blender:  & '$BlenderPath' --python '$Repo\tools\blender\blender_bridge.py' -- --port $BlenderPort"
Write-Host "  Claude:   start sessions in $Workspace and approve its blender MCP server once"
Write-Host "  Material: copy Content\, ChooseYourPath\ and the documents back into $Workspace from a backup"
