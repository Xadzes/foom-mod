Add-Type -AssemblyName System.Drawing
$root="$pwd/blockbench/blocks/crystals/v3"
$names='ether','fire','lightning','water','darkness','ice','earth','ascended_ether'
function Write-Sheet($files,$cols,$size,$target){
 $b=[Drawing.Bitmap]::new($cols*$size,[int][Math]::Ceiling($files.Count/$cols)*$size)
 $g=[Drawing.Graphics]::FromImage($b)
 $g.Clear([Drawing.Color]::FromArgb(19,15,28))
 $g.InterpolationMode='HighQualityBicubic'
 $i=0
 foreach($file in $files){
   $im=[Drawing.Image]::FromFile($file)
   $g.DrawImage($im,[int](($i%$cols)*$size),[int]([Math]::Floor($i/$cols)*$size),$size,$size)
   $i++
   $im.Dispose()
 }
 $b.Save($target,[Drawing.Imaging.ImageFormat]::Png)
 $g.Dispose()
 $b.Dispose()
}
Write-Sheet ($names | ForEach-Object {"$root/$_/previews/variant1.png"}) 4 360 "$root/overview.png"
Write-Sheet (0..2 | ForEach-Object {$v=$_; (0..7)+@('top') | ForEach-Object {"$root/ice/previews/$v-$_.png"}}) 9 144 "$root/ice-angles.png"
Write-Sheet ($names[0..6] | ForEach-Object {$n=$_; 'v2','variant1','variant2','variant3','night' | ForEach-Object {"$root/$n/previews/$_.png"}}) 5 240 "$root/comparison.png"
