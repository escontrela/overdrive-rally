package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Preferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceSavingsStoreTest {
  @Test void creditsEachCompletedEventOnceAcrossStoreRecreation() {
    var data=new HashMap<String,String>();
    var prefs=(Preferences)Proxy.newProxyInstance(Preferences.class.getClassLoader(),new Class[]{Preferences.class},
        (proxy,method,args)->switch(method.getName()) {
          case "getString" -> data.getOrDefault((String)args[0],args.length>1?(String)args[1]:"");
          case "putString" -> {data.put((String)args[0],(String)args[1]);yield proxy;}
          case "flush" -> null;
          default -> throw new UnsupportedOperationException(method.getName());
        });
    var a=new LibGdxRaceSavingsStore(()->prefs);
    assertEquals(0,a.balance());
    assertTrue(a.credit("race-1",600));
    assertFalse(a.credit("race-1",600));
    var b=new LibGdxRaceSavingsStore(()->prefs);
    assertEquals(600,b.balance());
    assertFalse(b.credit("race-1",600));
    assertTrue(b.credit("race-2",400));
    assertEquals(1000,b.balance());
    assertFalse(b.credit("race-3",0));
    assertEquals(1000,b.balance());
  }
}
