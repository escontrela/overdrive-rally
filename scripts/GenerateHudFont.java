import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
public class GenerateHudFont {
 public static void main(String[] args) throws Exception {
  Path out=Path.of(args[0]); Files.createDirectories(out);
  BufferedImage img=new BufferedImage(1024,768,BufferedImage.TYPE_INT_ARGB);
  Graphics2D g=img.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,64)); g.setColor(Color.WHITE);
  FontMetrics fm=g.getFontMetrics();
  StringBuilder s=new StringBuilder("info face=\"SansSerif\" size=64 bold=1 italic=0 charset=\"\" unicode=1 stretchH=100 smooth=1 aa=1 padding=0,0,0,0 spacing=0,0\ncommon lineHeight=80 base=64 scaleW=1024 scaleH=768 pages=1 packed=0\npage id=0 file=\"hud-sans.png\"\nchars count=95\n");
  for(int c=32;c<127;c++){int n=c-32,x=n%12*80,y=n/12*90,w=fm.charWidth((char)c);g.drawString(""+(char)c,x+2,y+64);Rectangle r=g.getFont().createGlyphVector(g.getFontRenderContext(), new char[]{(char)c}).getPixelBounds(g.getFontRenderContext(),0,0);s.append(String.format("char id=%d x=%d y=%d width=%d height=%d xoffset=%d yoffset=%d xadvance=%d page=0 chnl=15\n",c,x+2+r.x,y+64+r.y,Math.max(0,r.width),Math.max(0,r.height),r.x,64+r.y,w));}
  g.dispose();ImageIO.write(img,"png",out.resolve("hud-sans.png").toFile());Files.writeString(out.resolve("hud-sans.fnt"),s);
 }
}
