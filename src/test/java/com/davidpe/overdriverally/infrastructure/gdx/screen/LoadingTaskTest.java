package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LoadingTaskTest {
    @Test void preparationRunsOnceOffCallerAndPollingNeverWaitsForIt() throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var count=new AtomicInteger();
        Thread caller=Thread.currentThread();
        try(var loading=new LoadingTask<>(()->{
            assertNotSame(caller,Thread.currentThread());
            count.incrementAndGet();entered.countDown();
            try{release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            return 42;
        })){
            loading.start();loading.start();
            assertTrue(entered.await(2,TimeUnit.SECONDS));
            assertFalse(loading.ready());
            assertThrows(IllegalStateException.class,loading::result);
            release.countDown();awaitReady(loading);
            assertEquals(42,loading.result());assertEquals(1,count.get());
        }finally{release.countDown();}
    }
    @Test void failedPreparationIsReportedAndClosedOperationCannotPublish() throws Exception {
        try(var failing=new LoadingTask<Integer>(()->{throw new IllegalArgumentException("fixture");})){
            failing.start();awaitReady(failing);
            assertEquals("fixture",assertThrows(IllegalStateException.class,failing::result).getCause().getMessage());
        }
        var closed=new LoadingTask<>(()->9);
        closed.close();closed.start();
        assertFalse(closed.ready());assertThrows(IllegalStateException.class,closed::result);
    }
    @Test void panelAnimationChangesWithElapsedTimeAndWraps(){
        assertNotEquals(LoadingScreen.activeSegment(0),LoadingScreen.activeSegment(.25f));
        assertEquals(LoadingScreen.activeSegment(0),LoadingScreen.activeSegment(1));
        assertNotEquals(LoadingScreen.blinkOn(0),LoadingScreen.blinkOn(.4f));
    }
    private static void awaitReady(LoadingTask<?> task)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        while(!task.ready()&&System.nanoTime()<deadline)Thread.sleep(1);
        assertTrue(task.ready());
    }
}
