package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.CircuitLandscape;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;

/** Cached geometry for ground-only decorative bodies of water and visitor paths. */
public final class CircuitLandscapeRenderer {
    private static final Color SHORE = Color.valueOf("b7ab76");
    private static final Color SHALLOW = Color.valueOf("6eaba1");
    private static final Color WATER = Color.valueOf("497d91");
    private static final Color TRACK_EDGE = Color.valueOf("95875d");
    private static final Color TRACK_FILL = Color.valueOf("c2b080");
    private static final Color PAVED_PATH_EDGE = Color.valueOf("5e6267");
    private static final Color PAVED_PATH_FILL = Color.valueOf("96948a");
    private record Layer(Color color, float[] vertices, short[] triangles, Aabb bounds) {}
    private record Ripple(float x,float y,float length) {}
    private record Road(float[] points, float width, Aabb bounds) {}
    private final List<Layer> water = new ArrayList<>();
    private final List<Road> roads = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final boolean paved;

    public CircuitLandscapeRenderer(CircuitLandscape plan) {
        paved=plan.theme()==CircuitLandscape.GroundTheme.PAVED;
        for (var ground : plan.ground()) {
            if (ground.kind() == CircuitLandscape.GroundKind.WATER) {
                var outline = smooth(ground.points());
                layer(outline,1f,SHORE);
                layer(outline,.975f,SHALLOW);
                layer(outline,.92f,WATER);
                var b=ground.bounds();
                var rng=new java.util.Random(210);
                for(float y=b.minY()+95;y<b.maxY()-95;y+=88) {
                    for(float x=b.minX()+90;x<b.maxX()-90;x+=170) {
                        float px=x+rng.nextFloat()*70, py=y+rng.nextFloat()*40;
                        float length=25+rng.nextFloat()*48;
                        if(CircuitLandscape.inside(outline,px-30,py)&&CircuitLandscape.inside(outline,px+length+30,py)
                                &&CircuitLandscape.inside(outline,px,py-28)&&CircuitLandscape.inside(outline,px,py+28))
                            ripples.add(new Ripple(px,py,length));
                    }
                }
            } else if (ground.kind() == CircuitLandscape.GroundKind.PARK) {
                var outline=smooth(ground.points());
                layer(outline,1f,Color.valueOf("525a47"));
                layer(outline,.96f,Color.valueOf("7d8956"));
            } else {
                float[] vertices = new float[ground.points().size()*2];
                for(int i=0;i<ground.points().size();i++) {
                    vertices[i*2]=ground.points().get(i).x();
                    vertices[i*2+1]=ground.points().get(i).y();
                }
                roads.add(new Road(vertices,ground.width(),ground.bounds()));
            }
        }
    }

    private static List<TrackPoint> smooth(List<TrackPoint> polygon) {
        var result=polygon;
        for(int pass=0;pass<3;pass++) {
            List<TrackPoint> next=new ArrayList<>();
            for(int i=0;i<result.size();i++) {
                var a=result.get(i); var b=result.get((i+1)%result.size());
                next.add(new TrackPoint(a.x()*.75f+b.x()*.25f,a.y()*.75f+b.y()*.25f));
                next.add(new TrackPoint(a.x()*.25f+b.x()*.75f,a.y()*.25f+b.y()*.75f));
            }
            result=next;
        }
        return result;
    }

    private void layer(List<TrackPoint> points,float size,Color color) {
        float cx=0,cy=0;
        for(var p:points) { cx+=p.x(); cy+=p.y(); }
        cx/=points.size();cy/=points.size();
        float[] vertices=new float[points.size()*2];
        for(int i=0;i<points.size();i++) {
            vertices[i*2]=cx+(points.get(i).x()-cx)*size;
            vertices[i*2+1]=cy+(points.get(i).y()-cy)*size;
        }
        var triangles=new EarClippingTriangulator().computeTriangles(vertices).toArray();
        float minX=Float.POSITIVE_INFINITY,minY=minX,maxX=Float.NEGATIVE_INFINITY,maxY=maxX;
        for(int i=0;i<vertices.length;i+=2) {
            minX=Math.min(minX,vertices[i]); minY=Math.min(minY,vertices[i+1]);
            maxX=Math.max(maxX,vertices[i]); maxY=Math.max(maxY,vertices[i+1]);
        }
        water.add(new Layer(color,vertices,triangles,new Aabb(minX,minY,maxX,maxY)));
    }

    private static boolean visible(Aabb b,OrthographicCamera camera) {
        float hw=camera.viewportWidth*camera.zoom/2,hh=camera.viewportHeight*camera.zoom/2;
        return b.maxX()>=camera.position.x-hw&&b.minX()<=camera.position.x+hw
                &&b.maxY()>=camera.position.y-hh&&b.minY()<=camera.position.y+hh;
    }

    public void render(ShapeRenderer shapes, OrthographicCamera camera) {
        if(water.isEmpty()&&roads.isEmpty()) return;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        try {
            boolean waterVisible=false;
            for(var layer:water) {
                if(!visible(layer.bounds(),camera)) continue;
                waterVisible=true;
                shapes.setColor(layer.color());
                float[] v=layer.vertices(); short[] t=layer.triangles();
                for(int i=0;i<t.length;i+=3) {
                    int a=t[i]*2,b=t[i+1]*2,c=t[i+2]*2;
                    shapes.triangle(v[a],v[a+1],v[b],v[b+1],v[c],v[c+1]);
                }
            }
            if(waterVisible) {
                shapes.setColor(.34f,.53f,.59f,1f);
                for(var ripple:ripples) shapes.rectLine(ripple.x(),ripple.y(),ripple.x()+ripple.length(),ripple.y()+1.5f,1.8f);
            }
            for(var road:roads) {
                if(!visible(road.bounds(),camera)) continue;
                drawRoad(shapes,road,road.width(),paved ? PAVED_PATH_EDGE : TRACK_EDGE);
                drawRoad(shapes,road,road.width()*.8f,paved ? PAVED_PATH_FILL : TRACK_FILL);
            }
        } finally { shapes.end(); }
    }

    private static void drawRoad(ShapeRenderer shapes,Road road,float width,Color color) {
        shapes.setColor(color);
        var p=road.points();
        for(int i=0;i<p.length-2;i+=2) shapes.rectLine(p[i],p[i+1],p[i+2],p[i+3],width);
        for(int i=0;i<p.length;i+=2) shapes.circle(p[i],p[i+1],width/2,12);
    }
}
