package dev.momohub.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Pixel-independent drawing primitives shared by the in-game texture and preview. */
final class Pen {
    private static final String CJK = fontFamily("微", "Microsoft YaHei UI", "Microsoft YaHei",
        "PingFang SC", "Noto Sans CJK SC", "Source Han Sans SC", "WenQuanYi Micro Hei", "SimHei");
    private static final String LATIN = fontFamily("M", "Segoe UI", "Inter", "SansSerif");
    final Graphics2D g;

    Pen(BufferedImage canvas) {
        g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static String fontFamily(String test, String... candidates) {
        Set<String> available = Set.copyOf(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        return List.of(candidates).stream().filter(available::contains)
            .filter(f -> new Font(f, Font.PLAIN, 16).canDisplayUpTo(test) == -1).findFirst().orElse("Dialog");
    }

    static Color col(int rgb) { return new Color(rgb); }
    static Color alpha(int rgb, int opacity) { return new Color((rgb & 0xffffff) | (opacity << 24), true); }
    static GradientPaint grad(double x, double y, double x2, double y2, int start, int end) {
        return new GradientPaint((float)x, (float)y, col(start), (float)x2, (float)y2, col(end));
    }
    static RadialGradientPaint glow(double x, double y, double radius, int rgb, int opacity) {
        return new RadialGradientPaint((float)x, (float)y, (float)radius, new float[]{0,1},
            new Color[]{alpha(rgb,opacity),alpha(rgb,0)});
    }
    static Shape round(double x, double y, double w, double h, double radius) {
        return new RoundRectangle2D.Double(x,y,w,h,radius*2,radius*2);
    }
    static Shape oval(double x, double y, double w, double h) { return new Ellipse2D.Double(x,y,w,h); }
    static Path2D path(String data) {
        String[] words = data.split(" ");
        Path2D.Double path = new Path2D.Double();
        int i = 0;
        while (i < words.length) {
            switch (words[i++]) {
                case "M" -> path.moveTo(n(words[i++]),n(words[i++]));
                case "L" -> path.lineTo(n(words[i++]),n(words[i++]));
                case "Q" -> path.quadTo(n(words[i++]),n(words[i++]),n(words[i++]),n(words[i++]));
                case "C" -> path.curveTo(n(words[i++]),n(words[i++]),n(words[i++]),n(words[i++]),n(words[i++]),n(words[i++]));
                case "Z" -> path.closePath();
                default -> throw new IllegalArgumentException(data);
            }
        }
        return path;
    }
    private static double n(String s) { return Double.parseDouble(s); }
    static Shape poly(double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0],p[1]);
        for (int i=2;i<p.length;i+=2) path.lineTo(p[i],p[i+1]);
        path.closePath();
        return path;
    }
    void fill(Shape s, Paint p) { g.setPaint(p); g.fill(s); }
    void fill(Shape s, int color) { fill(s,col(color)); }
    void line(Shape s, Paint p, double width) {
        g.setStroke(new BasicStroke((float)width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(p);
        g.draw(s);
    }
    void line(Shape s, int color, double width) { line(s,col(color),width); }
    void line(String d, int color, double width) { line(path(d),color,width); }
    void shape(String d, Paint p) { fill(path(d),p); }
    void shape(String d, int color) { fill(path(d),color); }
    static final Font INPUT_FONT=new Font(CJK,Font.PLAIN,18);
    static final java.awt.font.FontRenderContext INPUT_CONTEXT=new java.awt.font.FontRenderContext(null,true,true);
    static int inputWidth(String text) { return (int)Math.round(INPUT_FONT.getStringBounds(text,INPUT_CONTEXT).getWidth()); }

    int width(String s,int size,boolean bold) {
        Font font=new Font(s.chars().anyMatch(i->i>255)?CJK:LATIN,bold?Font.BOLD:Font.PLAIN,size);
        return g.getFontMetrics(font).stringWidth(s);
    }
    String fit(String value,int max,int size,boolean bold) {
        if(width(value,size,bold)<=max) return value;
        int left=0,right=value.codePointCount(0,value.length());
        while(left+1<right) {
            int mid=(left+right)/2;
            if(width(value.substring(0,value.offsetByCodePoints(0,mid))+"…",size,bold)<=max) left=mid;
            else right=mid;
        }
        return value.substring(0,value.offsetByCodePoints(0,left))+"…";
    }
    void text(String s, double x, double midY, int size, int color, boolean bold, boolean centered) {
        Font font = new Font(s.chars().anyMatch(i -> i>255) ? CJK : LATIN, bold?Font.BOLD:Font.PLAIN, size);
        g.setFont(font);
        g.setColor(col(color));
        FontMetrics fm = g.getFontMetrics();
        double left = centered ? x - fm.getStringBounds(s,g).getWidth()/2 : x;
        g.drawString(s,(float)left,(float)(midY+(fm.getAscent()-fm.getDescent())/2.0));
    }
    void label(String s,double x,double y,int size,int color) { text(s,x,y,size,color,false,false); }
    void title(String s,double x,double y,int size,int color) { text(s,x,y,size,color,true,false); }
    void center(String s,double x,double y,int size,int color) { text(s,x,y,size,color,true,true); }
}
