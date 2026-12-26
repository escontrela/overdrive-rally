package com.davidpe.overdriverally.domain.effect;

/**
 * Bounded, world-space pool shared by rubber marks and coloured collision fragments.
 * All slots are preallocated; overflow recycles the oldest insertion. No gameplay state
 * or GL resource is owned here.
 */
public final class GroundMarkPool {
  public enum Kind { RUBBER, BODYWORK }
  public static final float DEBRIS_MIN_IMPULSE=95f;
  public static final float DEBRIS_LIFETIME=8f;
  private static final float DEBRIS_FLIGHT=.64f, DRAG=5f;
  private final Particle[] slots;
  private int count,next;

  public GroundMarkPool(int capacity) {
    if(capacity<=0)throw new IllegalArgumentException("Invalid mark capacity");
    slots=new Particle[capacity];
    for(int i=0;i<capacity;i++)slots[i]=new Particle();
  }
  public int count(){return count;}
  public int capacity(){return slots.length;}

  public Particle particle(int index) {
    if(index<0||index>=count)throw new IndexOutOfBoundsException(index);
    int seen=0;
    for(Particle p:slots)if(p.active&&seen++==index)return p;
    throw new IndexOutOfBoundsException(index);
  }

  /** Render traversal without scanning the pool from the beginning for each active mark. */
  public Particle slot(int index) { return slots[index]; }

  private Particle acquire(Kind kind,float x,float y,float vx,float vy,float radius,float life) {
    Particle p=slots[next];next=(next+1)%slots.length;
    if(!p.active)count++;
    p.active=true;p.kind=kind;p.x=x;p.y=y;p.vx=vx;p.vy=vy;
    p.age=0;p.radius=radius;p.lifetime=life;
    p.angle=p.spin=p.shade=0;p.rgb=0;
    return p;
  }

  void rubber(float x,float y,float vx,float vy,float radius,float shade,float life) {
    acquire(Kind.RUBBER,x,y,vx,vy,radius,life).shade=shade;
  }

  /** Eject a burst at the actual contact point. The resolved linear impulse controls
   * the escape direction; some tangential outgoing chassis motion is inherited. */
  public int fragments(float x,float y,float vx,float vy,float dvx,float dvy,float strength,int rgb) {
    if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(vx)||!Float.isFinite(vy)
        ||!Float.isFinite(dvx)||!Float.isFinite(dvy)||!Float.isFinite(strength)
        ||strength<DEBRIS_MIN_IMPULSE)return 0;
    float impulse=(float)Math.hypot(dvx,dvy);
    if(impulse<.1f)return 0;
    float severity=Math.min(1f,(strength-DEBRIS_MIN_IMPULSE)/240f);
    int pieces=5+Math.round(9*severity);
    float dirX=dvx/impulse,dirY=dvy/impulse;
    float velocity=(float)Math.hypot(vx,vy);
    if(velocity>1){dirX+=.42f*vx/velocity;dirY+=.42f*vy/velocity;}
    double base=Math.atan2(dirY,dirX);
    // Deterministic fan with alternating irregular sizes; no global RNG or frame dependence.
    for(int i=0;i<pieces;i++) {
      int variation=(i*17+next*7)%11;
      double angle=base+(i/(double)(pieces-1)-.5)*2.1+(variation-5)*.035;
      float speed=(60f+125f*severity)*(.60f+.08f*variation);
      float dx=(float)Math.cos(angle),dy=(float)Math.sin(angle);
      Particle p=acquire(Kind.BODYWORK,x+dx*2.7f,y+dy*2.7f,dx*speed,dy*speed,
          1.8f+(variation%5)*.32f,DEBRIS_LIFETIME);
      p.rgb=rgb&0xffffff;
      p.shade=.78f+.05f*(variation%5);
      p.angle=(float)angle+(variation-5)*.17f;
      p.spin=(variation-5)*1.5f;
    }
    return pieces;
  }

  public void age(float dt) {
    if(!Float.isFinite(dt)||dt<=0)return;
    for(Particle p:slots) {
      if(!p.active)continue;
      if(p.kind==Kind.RUBBER){p.x+=p.vx*dt;p.y+=p.vy*dt;}
      else {
        float travel=Math.max(0,Math.min(dt,DEBRIS_FLIGHT-p.age));
        if(travel>0){
          float decay=(float)Math.exp(-DRAG*travel);
          float distance=(1-decay)/DRAG;
          p.x+=p.vx*distance;p.y+=p.vy*distance;p.angle+=p.spin*distance;
          p.vx*=decay;p.vy*=decay;p.spin*=decay;
        }
      }
      p.age+=dt;
      if(p.age>=p.lifetime){p.active=false;count--;}
    }
  }

  public void clear(){count=next=0;for(Particle p:slots)p.active=false;}

  public static final class Particle {
    private Kind kind;
    private float x,y,vx,vy,age,radius,lifetime,shade,angle,spin;
    private int rgb;
    private boolean active;
    public boolean active(){return active;}
    public Kind kind(){return kind;}
    public float x(){return x;}
    public float y(){return y;}
    public float ageSeconds(){return age;}
    public float radius(){return radius;}
    public float shade(){return shade;}
    public int rgb(){return rgb;}
    public float angle(){return angle;}
    public float alpha(){
      return kind==Kind.RUBBER?Math.max(0f,.78f*(1f-age/lifetime))
          :Math.max(0f,.96f*Math.min(1,(lifetime-age)/2f));
    }
  }
}
