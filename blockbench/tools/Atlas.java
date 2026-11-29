// Uses the JDK PNG reader so indexed, grayscale and RGBA versions of the same image compare by pixel.
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

class Atlas {
    static BufferedImage decode(InputStream input) throws IOException {
        return decode(input, true);
    }

    static BufferedImage decode(InputStream input, boolean foomSize) throws IOException {
        var img = ImageIO.read(input);
        if (img == null || foomSize && (img.getWidth()!=128 || img.getHeight()!=64)) throw new IOException("Invalid PNG atlas size");
        var result = new BufferedImage(img.getWidth(),img.getHeight(),BufferedImage.TYPE_INT_ARGB);
        boolean gray = img.getColorModel().getColorSpace().getType()==ColorSpace.TYPE_GRAY;
        for (int y=0;y<img.getHeight();y++) for (int x=0;x<img.getWidth();x++) {
            int rgba = img.getRGB(x,y);
            if (gray) {
                int max = (1 << img.getSampleModel().getSampleSize(0))-1;
                int level = Math.round(img.getRaster().getSample(x,y,0)*255f/max);
                rgba = (rgba & 0xff000000) | level*0x010101;
            }
            result.setRGB(x,y,rgba);
        }
        return result;
    }

    public static void main(String[] args) throws IOException {
        BufferedImage atlas;
        boolean studio = args[1].equals("studio");
        try (var in=Files.newInputStream(Path.of(args[0]))) { atlas=decode(in, !studio); }
        if (args[1].equals("check")) {
            byte[] data=System.in.readAllBytes();
            if (data.length==0) return;
            var embedded=decode(new ByteArrayInputStream(data));
            for (int y=0;y<64;y++) for(int x=0;x<128;x++) {
                int a=atlas.getRGB(x,y), b=embedded.getRGB(x,y);
                if (a!=b && ((a|b)>>>24)!=0) throw new IOException("Embedded and external PNG differ at "+x+","+y+". Save the painted PNG and project together.");
            }
        } else {
            for (int i=studio?2:1;i<args.length;i++) {
                int tint=Integer.parseInt(args[i],16);
                var out=new BufferedImage(atlas.getWidth(),atlas.getHeight(),BufferedImage.TYPE_INT_ARGB);
                for (int y=0;y<atlas.getHeight();y++) for(int x=0;x<atlas.getWidth();x++) {
                    int pixel=atlas.getRGB(x,y);
                    int value=pixel & 0xff000000;
                    for(int shift : new int[]{0,8,16})
                        value |= (((pixel>>>shift)&255)*((tint>>>shift)&255)/255)<<shift;
                    out.setRGB(x,y,value);
                }
                var bytes=new ByteArrayOutputStream();
                ImageIO.write(out,"png",bytes);
                System.out.println(Base64.getEncoder().encodeToString(bytes.toByteArray()));
            }
        }
    }
}
