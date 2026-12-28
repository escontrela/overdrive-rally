package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.geography.Country;

/** Compact vector flags; no fonts, downloaded assets or native resources. */
final class BriefingFlag {
  private static final Color RED = Color.valueOf("cf303d");
  private static final Color GREEN = Color.valueOf("16805a");
  private static final Color GOLD = Color.valueOf("f4c64d");
  private static final Color BLUE = Color.valueOf("1957af");
  private static final Color BLACK = Color.valueOf("151719");
  private BriefingFlag() {}

  static void draw(ShapeRenderer s, Country country, float x, float y, float w, float h) {
    s.setColor(Color.valueOf("72808d")); s.rect(x-1,y-1,w+2,h+2);
    switch (country) {
      case SPAIN -> {
        s.setColor(RED); s.rect(x,y,w,h);
        s.setColor(GOLD); s.rect(x,y+h/4,w,h/2);
        s.setColor(RED); s.rect(x+w*.28f,y+h*.37f,w*.095f,h*.26f);
      }
      case PORTUGAL -> {
        s.setColor(RED); s.rect(x,y,w,h);
        s.setColor(GREEN); s.rect(x,y,w*.4f,h);
        s.setColor(GOLD); s.circle(x+w*.4f,y+h*.5f,h*.25f,16);
        s.setColor(RED); s.rect(x+w*.35f,y+h*.38f,w*.1f,h*.24f);
        s.setColor(Color.WHITE); s.rect(x+w*.375f,y+h*.43f,w*.05f,h*.14f);
      }
      case ITALY, MEXICO, BELGIUM -> {
        vertical(s,x,y,w,h,country == Country.BELGIUM ? BLACK : GREEN,
            country == Country.BELGIUM ? GOLD : Color.WHITE, RED);
        if (country == Country.MEXICO) {
          s.setColor(Color.valueOf("93663b")); s.circle(x+w/2,y+h/2,h*.14f,12);
          s.setColor(GREEN); s.rect(x+w*.44f,y+h*.32f,w*.12f,h*.08f);
        }
      }
      case GERMANY -> {
        s.setColor(GOLD); s.rect(x,y,w,h/3);
        s.setColor(RED); s.rect(x,y+h/3,w,h/3);
        s.setColor(BLACK); s.rect(x,y+h*2/3,w,h/3);
      }
      case CHILE -> {
        s.setColor(RED); s.rect(x,y,w,h/2);
        s.setColor(Color.WHITE); s.rect(x,y+h/2,w,h/2);
        s.setColor(BLUE); s.rect(x,y+h/2,w/3,h/2);
        star(s,x+w/6,y+h*.75f,h*.18f);
      }
    }
  }

  private static void vertical(ShapeRenderer s,float x,float y,float w,float h,
      Color left,Color middle,Color right) {
    s.setColor(left); s.rect(x,y,w/3,h);
    s.setColor(middle); s.rect(x+w/3,y,w/3,h);
    s.setColor(right); s.rect(x+w*2/3,y,w/3,h);
  }

  private static void star(ShapeRenderer s,float x,float y,float r) {
    s.setColor(Color.WHITE);
    for (int i=0;i<5;i++) {
      double a=Math.PI/2+i*Math.PI*2/5, b=a+Math.PI/5, c=a-Math.PI/5;
      s.triangle(x+(float)Math.cos(a)*r,y+(float)Math.sin(a)*r,
          x+(float)Math.cos(b)*r*.4f,y+(float)Math.sin(b)*r*.4f,
          x+(float)Math.cos(c)*r*.4f,y+(float)Math.sin(c)*r*.4f);
    }
    s.circle(x,y,r*.35f,10);
  }
}
