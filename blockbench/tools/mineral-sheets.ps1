Add-Type -AssemblyName System.Drawing
$elements='ether','fire','water','earth','ice','lightning','darkness'
$labels='ЭФИР','ОГОНЬ','ВОДА','ЗЕМЛЯ','ЛЁД','МОЛНИЯ','ТЬМА'
$root='blockbench/blocks/crystals/v2'
$tex='src/main/resources/assets/foom/textures'
function Write-CrystalSheet($name,$rows,$size,$cols=7){
 $bitmap=[Drawing.Bitmap]::new($size*$cols,38+$size*$rows.Count)
 $g=[Drawing.Graphics]::FromImage($bitmap)
 $g.Clear([Drawing.Color]::FromArgb(19,16,30))
 $font=[Drawing.Font]::new('Arial',11,[Drawing.FontStyle]::Bold)
 for($i=0;$i -lt $cols;$i++){
  $e=$elements[$i]
  $g.DrawString($labels[$i],$font,[Drawing.Brushes]::Lavender,$i*$size+12,10)
  $n=0
  foreach($r in $rows){
   $path=switch -Regex ($r){
    '^item' {"$tex/item/${e}_$($r.Substring(4)).png";break}
    '^build' {"$tex/block/crystal_building/$e/$($r.Substring(5)).png";break}
    '^tex' {"$root/$e/$($r.Substring(3)).png";break}
    '^foom' {"build/dev-runs/elemental_v4/${e}_close.png";break}
    default {"build/dev-runs/crystal-art/${e}_$r.png"}
   }
   $img=[Drawing.Image]::FromFile((Resolve-Path $path).Path)
   $g.InterpolationMode=if($img.Width -lt $size){[Drawing.Drawing2D.InterpolationMode]::NearestNeighbor}else{[Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic}
   $g.PixelOffsetMode=[Drawing.Drawing2D.PixelOffsetMode]::Half
   $scale=($size-4)/[Math]::Max($img.Width,$img.Height)
   $w=[int]($scale*$img.Width);$h=[int]($scale*$img.Height)
   $g.DrawImage($img,[int]($size*$i+($size-$w)/2),[int](38+$n*$size+($size-$h)/2),$w,$h)
   $img.Dispose()
   $n++
  }
 }
 $bitmap.Save("$pwd/$root/previews/$name.png",[Drawing.Imaging.ImageFormat]::Png)
 $g.Dispose();$bitmap.Dispose();$font.Dispose()
}
Write-CrystalSheet overview @('0') 300
Write-CrystalSheet variants @('0','1','2') 224
Write-CrystalSheet silhouettes @('flat','side') 192
Write-CrystalSheet glow @('0','night') 224
Write-CrystalSheet before-after @('old','0') 292 4
Write-CrystalSheet materials @('itemcrystal','itemcore','buildraw','buildcut','buildbricks','buildpillar_side','buildpillar_top') 128
Write-CrystalSheet atlases @('texcrystal_base','texcrystal_emissive','texrock_base','texrock_emissive') 192
Write-CrystalSheet fooms @('foom','0') 240
