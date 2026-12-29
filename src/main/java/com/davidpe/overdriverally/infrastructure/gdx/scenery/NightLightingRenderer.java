package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.track.CircuitLighting;
import java.util.List;
import java.util.Objects;

/** Reusable night world pass. Additive light map multiplied over the completed world, before HUD.
 * It knows only camera, immutable fixture positions and caller-owned read-only vehicle snapshots.
 */
public final class NightLightingRenderer implements Disposable {
  private static final Color ROAD = new Color(.76f,.86f,.99f,1);
  private static final Color PIT = new Color(.98f,.90f,.65f,1);
  private static final Color VISITOR = new Color(.87f,.62f,.34f,1);
  private static final Color BUILDING = new Color(.82f,.72f,.51f,1);
  private static final Color HEADLIGHT = new Color(.90f,.96f,1f,1);
  private static final Color CAR_FILL = new Color(.23f,.27f,.32f,1);
  private static final Color TAIL = Color.valueOf("a84039");
  private static final Color BRAKE = Color.valueOf("ff473f");
  private static final Color HEAD_BULB = Color.valueOf("edf6ff");
  private static final Color POLE = Color.valueOf("36404a");
  private static final Color BULB = Color.valueOf("f4f3df");
  private static final Color WARM_BULB = Color.valueOf("ffcf86");
  private static final float BEAM_LENGTH=285f,BEAM_WIDTH=106f;

  /** Vehicle light locations use each sprite's measured visible dimensions. */
  public record VehicleLights(Astra.Snapshot pose, float halfLength, float halfWidth) {
    public VehicleLights {
      Objects.requireNonNull(pose);
      if(!Float.isFinite(halfLength)||!Float.isFinite(halfWidth)||halfLength<=0||halfWidth<=0)
        throw new IllegalArgumentException("Invalid vehicle dimensions");
    }
    public static VehicleLights from(Astra.Snapshot pose,AstraSpriteLayout layout) {
      return pose==null?null:new VehicleLights(pose,
          layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT)/2,
          layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT)/2);
    }
    public float lampX(int side) {
      return pose.x()+pose.forwardX()*(halfLength-4)+pose.rightX()*side*halfWidth*.58f;
    }
    public float lampY(int side) {
      return pose.y()+pose.forwardY()*(halfLength-4)+pose.rightY()*side*halfWidth*.58f;
    }
    public float tailX(int side) {
      return pose.x()-pose.forwardX()*(halfLength-4)+pose.rightX()*side*halfWidth*.67f;
    }
    public float tailY(int side) {
      return pose.y()-pose.forwardY()*(halfLength-4)+pose.rightY()*side*halfWidth*.67f;
    }
  }

  private final List<CircuitLighting.Light> fixtures;
  private final FrameBuffer lightMap;
  private final Texture radial,beam;
  private final TextureRegion mask,beamRegion;
  private final SpriteBatch batch;
  private boolean disposed;
  private int visibleFixtures;
  private int visibleCars;

  public NightLightingRenderer(List<CircuitLighting.Light> fixtures,int width,int height) {
    this.fixtures=List.copyOf(fixtures);
    FrameBuffer createdMap=null;
    Texture createdRadial=null,createdBeam=null;
    SpriteBatch createdBatch=null;
    try {
      createdMap=new FrameBuffer(Pixmap.Format.RGBA8888,width,height,false);
      createdMap.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
      createdRadial=texture(false);
      createdBeam=texture(true);
      createdBatch=new SpriteBatch();
    } catch (RuntimeException|Error failure) {
      if(createdMap!=null)createdMap.dispose();
      if(createdRadial!=null)createdRadial.dispose();
      if(createdBeam!=null)createdBeam.dispose();
      if(createdBatch!=null)createdBatch.dispose();
      throw failure;
    }
    lightMap=createdMap; radial=createdRadial; beam=createdBeam; batch=createdBatch;
    mask=new TextureRegion(lightMap.getColorBufferTexture());
    mask.flip(false,true);
    beamRegion=new TextureRegion(beam);
  }

  private static Texture texture(boolean beam) {
    int size=256;
    Pixmap pixels=new Pixmap(size,size,Pixmap.Format.RGBA8888);
    try {
      pixels.setBlending(Pixmap.Blending.None);
      for(int y=0;y<size;y++) for(int x=0;x<size;x++) {
        float u=2f*x/(size-1)-1f, v=1f-y/(float)(size-1);
        float alpha;
        if(beam) {
          float width=.065f+.76f*(float)Math.sqrt(v);
          float spread=1f-smooth(.22f,1f,Math.abs(u)/width);
          alpha=spread*(1f-smooth(.12f,1f,v))*.91f;
        } else {
          float r=(float)Math.hypot(u,2*v-1);
          alpha=1f-smooth(.04f,1f,r);
          alpha*=alpha;
        }
        pixels.drawPixel(x,y,0xffffff00 | Math.round(alpha*255));
      }
      var t=new Texture(pixels);
      t.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
      t.setWrap(Texture.TextureWrap.ClampToEdge,Texture.TextureWrap.ClampToEdge);
      return t;
    } finally { pixels.dispose(); }
  }

  private static float smooth(float low,float high,float x) {
    float t=Math.max(0,Math.min(1,(x-low)/(high-low)));
    return t*t*(3-2*t);
  }

  /** Render the illumination texture before the main world pass, avoiding nested framebuffers. */
  public void prepare(OrthographicCamera camera,VehicleLights player,VehicleLights rival) {
    prepareField(camera, java.util.Arrays.asList(player,rival));
  }
  public void prepareField(OrthographicCamera camera,java.util.List<VehicleLights> vehicles) {
    assertLive();
    lightMap.begin();
    try {
      Gdx.gl.glClearColor(.16f,.20f,.34f,1f);
      Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
      batch.setProjectionMatrix(camera.combined);
      batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE);
      batch.begin();
      visibleFixtures=visibleCars=0;
      try {
        for(var light:fixtures) {
          var p=light.center();
          if(!visible(camera,p.x(),p.y(),light.radius())) continue;
          visibleFixtures++;
          Color color=switch(light.kind()) {
            case ROAD -> ROAD;
            case PIT -> PIT;
            case VISITOR -> VISITOR;
            case BUILDING -> BUILDING;
          };
          drawRadial(p.x(),p.y(),light.radius(),color);
          drawRadial(light.emitter().x(),light.emitter().y(),32,color);
        }
        for(var car:vehicles)drawHeadlights(camera,car);
      } finally { batch.end(); }
    } finally {
      lightMap.end();
      batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
      batch.setColor(Color.WHITE);
    }
  }

  private void drawHeadlights(OrthographicCamera camera,VehicleLights car) {
    if(car==null || !visible(camera,car.pose().x(),car.pose().y(),BEAM_LENGTH+car.halfLength())) return;
    visibleCars++;
    drawRadial(car.pose().x(),car.pose().y(),car.halfLength()+20,CAR_FILL);
    for(int side=-1;side<=1;side+=2) {
      float x=car.lampX(side),y=car.lampY(side);
      batch.setColor(HEADLIGHT);
      batch.draw(beamRegion,x-BEAM_WIDTH/2,y,BEAM_WIDTH/2,0,
          BEAM_WIDTH,BEAM_LENGTH,1,1,-car.pose().headingDegrees());
      drawRadial(x,y,18,HEADLIGHT);
    }
  }

  private void drawRadial(float x,float y,float radius,Color color) {
    batch.setColor(color);
    batch.draw(radial,x-radius,y-radius,2*radius,2*radius);
  }

  /** Render the actual pole arms below the world light mask. They have no collision body. */
  public void drawFixtures(ShapeRenderer shapes,OrthographicCamera camera) {
    assertLive();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      for(var light:fixtures) {
        if(!light.hasPole()||!visible(camera,light.poleBase().x(),light.poleBase().y(),40))continue;
        shapes.setColor(POLE);
        shapes.circle(light.poleBase().x(),light.poleBase().y(),4,12);
        shapes.rectLine(light.poleBase().x(),light.poleBase().y(),
            light.emitter().x(),light.emitter().y(),3);
        shapes.circle(light.emitter().x(),light.emitter().y(),5,12);
      }
    } finally { shapes.end(); }
  }

  /** Multiply the world RGB by the light map in the exact world camera rectangle. HUD follows. */
  public void composite(OrthographicCamera camera) {
    assertLive();
    float width=camera.viewportWidth*camera.zoom,height=camera.viewportHeight*camera.zoom;
    batch.setProjectionMatrix(camera.combined);
    batch.setColor(Color.WHITE);
    batch.setBlendFunctionSeparate(GL20.GL_DST_COLOR,GL20.GL_ZERO,GL20.GL_ONE,GL20.GL_ZERO);
    batch.begin();
    try {
      batch.draw(mask,camera.position.x-width/2,camera.position.y-height/2,width,height);
    } finally {
      batch.end();
      batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
    }
  }

  /** Local atmospheric scattering: soft additive haze from the same world-space light sources.
   * Drawn after the illumination multiplication, so beams are visible even on dark asphalt.
   * This is a 2D light-volume approximation, not volumetric ray marching. */
  public void drawAtmosphere(OrthographicCamera camera, List<VehicleLights> vehicles, float strength) {
    assertLive();
    if (strength <= 0f) return;
    batch.setProjectionMatrix(camera.combined);
    batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA,GL20.GL_ONE,GL20.GL_ZERO,GL20.GL_ONE);
    batch.begin();
    try {
      for (var light:fixtures) {
        var p=light.emitter();
        float radius=Math.min(105f,light.radius()*.52f);
        if(!visible(camera,p.x(),p.y(),radius))continue;
        Color tint=switch(light.kind()) {
          case ROAD -> ROAD;
          case PIT -> PIT;
          case VISITOR -> VISITOR;
          case BUILDING -> BUILDING;
        };
        batch.setColor(tint.r,tint.g,tint.b,strength*.46f);
        batch.draw(radial,p.x()-radius,p.y()-radius,2*radius,2*radius);
        float halo=radius*.35f;
        batch.setColor(tint.r,tint.g,tint.b,strength*.70f);
        batch.draw(radial,p.x()-halo,p.y()-halo,2*halo,2*halo);
      }
      for (var car:vehicles) {
        if (car==null || !visible(camera,car.pose().x(),car.pose().y(),BEAM_LENGTH+car.halfLength()))continue;
        for(int side=-1;side<=1;side+=2) {
          float x=car.lampX(side),y=car.lampY(side),w=BEAM_WIDTH*1.35f;
          batch.setColor(HEADLIGHT.r,HEADLIGHT.g,HEADLIGHT.b,strength*.47f);
          batch.draw(beamRegion,x-w/2,y,w/2,0,w,BEAM_LENGTH*1.13f,1,1,-car.pose().headingDegrees());
          batch.setColor(HEADLIGHT.r,HEADLIGHT.g,HEADLIGHT.b,strength*.85f);
          batch.draw(radial,x-20,y-20,40,40);
        }
      }
    } finally {
      batch.end();
      batch.setColor(Color.WHITE);
      batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
    }
  }

  /** Emissive cores are drawn after multiplication, without whitening the entire body of a car. */
  public void drawEmitters(ShapeRenderer shapes,OrthographicCamera camera,VehicleLights player,
      VehicleLights rival) {
    drawEmittersField(shapes,camera,java.util.Arrays.asList(player,rival));
  }
  public void drawEmittersField(ShapeRenderer shapes,OrthographicCamera camera,java.util.List<VehicleLights> vehicles) {
    assertLive();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      for(var light:fixtures) if(visible(camera,light.emitter().x(),light.emitter().y(),10)) {
        shapes.setColor(light.kind()==CircuitLighting.Kind.ROAD?BULB:WARM_BULB);
        shapes.circle(light.emitter().x(),light.emitter().y(),light.hasPole()?3.4f:2.6f,12);
      }
      for(var car:vehicles)drawCarCores(shapes,camera,car);
    } finally { shapes.end(); }
  }

  /** Submit only emitting bulbs, not the already illuminated ground or bright paint. */
  public void emitBloom(SelectiveBloom bloom,List<VehicleLights> vehicles) {
    for(var light:fixtures) {
      var p=light.emitter();
      bloom.emitter(p.x(),p.y(),light.hasPole()?20f:15f,
          light.kind()==CircuitLighting.Kind.ROAD?BULB:WARM_BULB,.85f);
    }
    emitVehicleBloom(bloom,vehicles,true);
  }

  public static void emitVehicleBloom(SelectiveBloom bloom,List<VehicleLights> vehicles,boolean night) {
    for(var car:vehicles) {
      if(car==null) continue;
      boolean braking=car.pose().handbrakeHeld()||car.pose().brakingLights();
      boolean reverse=car.pose().reverseEngaged();
      for(int side=-1;side<=1;side+=2) {
        if(night) bloom.emitter(car.lampX(side),car.lampY(side),13f,HEAD_BULB,.85f);
        if(braking||reverse||night) bloom.emitter(car.tailX(side),car.tailY(side),
            braking||reverse?11f:7f,braking?BRAKE:reverse?HEAD_BULB:TAIL,
            braking||reverse?.65f:.20f);
      }
    }
  }

  private void drawCarCores(ShapeRenderer shapes,OrthographicCamera camera,VehicleLights car) {
    if(car==null||!visible(camera,car.pose().x(),car.pose().y(),car.halfLength()+8))return;
    shapes.setColor(HEAD_BULB);
    for(int side=-1;side<=1;side+=2) shapes.circle(car.lampX(side),car.lampY(side),2.4f,10);
    shapes.setColor(car.pose().handbrakeHeld()||car.pose().brakingLights()?BRAKE:
        car.pose().reverseEngaged()?HEAD_BULB:TAIL);
    for(int side=-1;side<=1;side+=2) shapes.circle(car.tailX(side),car.tailY(side),1.8f,10);
  }

  private static boolean visible(OrthographicCamera camera,float x,float y,float radius) {
    return Math.abs(x-camera.position.x)<=camera.viewportWidth*camera.zoom/2+radius
        &&Math.abs(y-camera.position.y)<=camera.viewportHeight*camera.zoom/2+radius;
  }

  public int visibleFixtures(){return visibleFixtures;}
  public int visibleCars(){return visibleCars;}
  private void assertLive(){if(disposed)throw new IllegalStateException("Lighting disposed");}

  @Override public void dispose() {
    if(disposed)return;
    disposed=true;
    batch.dispose(); beam.dispose(); radial.dispose(); lightMap.dispose();
  }
}
