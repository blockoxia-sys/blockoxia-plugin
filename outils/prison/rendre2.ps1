# Rend une ou plusieurs vues de rendu.html avec Edge sans fenetre. Usage : rendre.ps1 -Vues 0,1,2 -L 1920 -H 1080
param([int[]]$Vues = @(0), [int]$L = 1920, [int]$H = 1080, [int]$Budget = 60000)
$R = Split-Path -Parent $MyInvocation.MyCommand.Path
$edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
foreach ($v in $Vues) {
    $url = "file:///" + ($R -replace '\\', '/') + "/rendu2.html#vue=$v&w=$L&h=$H"
    $out = "$R\v2_$v.png"
    if (Test-Path $out) { Remove-Item $out }
    $a = @("--headless=new", "--user-data-dir=$R\profil", "--disable-gpu-sandbox", "--use-angle=swiftshader", "--enable-unsafe-swiftshader",
           "--hide-scrollbars", "--window-size=$L,$H", "--virtual-time-budget=$Budget", "--run-all-compositor-stages-before-draw",
           "--screenshot=$out", $url)
    $t = Get-Date
    $p = Start-Process -FilePath $edge -ArgumentList $a -Wait -PassThru -WindowStyle Hidden
    $s = [int]((Get-Date) - $t).TotalSeconds
    if (Test-Path $out) { "vue $v : $((Get-Item $out).Length) octets en $s s" } else { "vue $v : RATEE (code $($p.ExitCode))" }
}

