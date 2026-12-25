package dev.momohub.ui;

import java.awt.geom.AffineTransform;
import static dev.momohub.ui.Pen.*;

enum Glyph {
    SLIDERS("M 3 6 L 7 6 M 13 6 L 21 6 M 3 17 L 12 17 M 18 17 L 21 17"),
    KEYBOARD("M 6 9 L 6 9.2 M 10 9 L 10 9.2 M 14 9 L 14 9.2 M 18 9 L 18 9.2 M 7 14 L 17 14"),
    GRID("M 4 3 L 9 3 Q 10 3 10 4 L 10 9 Q 10 10 9 10 L 4 10 Q 3 10 3 9 L 3 4 Q 3 3 4 3 Z"),
    LIST("M 4 5 L 5 5 M 10 5 L 21 5 M 4 12 L 5 12 M 10 12 L 21 12 M 4 19 L 5 19 M 10 19 L 21 19"),
    SEARCH("M 16 16 L 21 21"),
    CLOUD("M 6 17 C -1 15 1 8 5 8 C 7 0 18 1 19 9 C 24 9 24 16 19 17 M 12 10 L 12 21 M 8 17 L 12 21 L 16 17"),
    X("M 5 5 L 19 19 M 19 5 L 5 19"),
    STAR("M 12 2 L 15.2 8.3 L 22 9.4 L 17 14.4 L 18.2 21.4 L 12 18 L 5.8 21.4 L 7 14.4 L 2 9.4 L 8.8 8.3 Z"),
    NEXT("M 9 5 L 16 12 L 9 19"),
    BACK("M 15 5 L 8 12 L 15 19"),
    DOWN("M 6 9 L 12 15 L 18 9"),
    CHECK("M 4 12 L 10 18 L 21 6"),
    EYE("M 2 12 Q 12 -2 22 12 Q 12 26 2 12 Z"),
    HIDE("M 2 12 Q 12 -2 22 12 Q 12 26 2 12 Z M 3 3 L 21 21"),
    COPY("M 5 16 L 4 16 Q 2 16 2 14 L 2 4 Q 2 2 4 2 L 14 2 Q 16 2 16 4 L 16 5"),
    RELOAD("M 21 10 C 19 1 6 0 3 10 M 3 14 C 6 24 19 23 21 14 M 21 4 L 21 10 L 15 10 M 3 20 L 3 14 L 9 14"),
    GLOBE("M 2 12 L 22 12 M 12 2 Q 4 12 12 22 Q 20 12 12 2"),
    INFO("M 12 11 L 12 17 M 12 7 L 12 7.3"),
    MOUSE("M 12 6 L 12 9 M 4 11 L 20 11");

    private final java.awt.Shape shape;
    Glyph(String d) { shape=path(d); }

    void at(Pen p,double cx,double cy,double size,int color) { at(p,cx,cy,size,color,false); }
    void at(Pen p,double cx,double cy,double size,int color,boolean filled) {
        AffineTransform t=p.g.getTransform();
        p.g.translate(cx-size/2,cy-size/2);
        p.g.scale(size/24,size/24);
        if(this==KEYBOARD) p.line(round(1,4,22,16,3),color,1.8);
        if(this==COPY) p.line(round(8,8,14,14,2),color,2);
        if(this==SLIDERS) {p.line(oval(7,3,6,6),color,2);p.line(oval(12,14,6,6),color,2);}
        if (this==SEARCH) p.line(oval(3,3,14.5,14.5),color,2);
        if (this==EYE || this==HIDE) p.line(oval(9,9,6,6),color,2);
        if (this==INFO || this==GLOBE) p.line(oval(2,2,20,20),color,1.9);
        if (this==MOUSE) p.line(round(4,1,16,22,8),color,1.9);
        if (this==GRID) {
            for(int x : new int[]{3,14}) for(int y : new int[]{3,14}) {
                var tile=round(x,y,7,7,1.6);
                if(filled) p.fill(tile,color); else p.line(tile,color,2);
            }
        } else {
            if (filled) p.fill(shape,color);
            p.line(shape,color,2);
        }
        p.g.setTransform(t);
    }
}
