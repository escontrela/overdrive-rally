package com.davidpe.overdriverally.infrastructure.gdx.screen;

import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Supplier;

/** A single GL-free preparation job. Never waits for unfinished work on the rendering thread. */
final class LoadingTask<T> implements AutoCloseable {
    private final FutureTask<T> task;
    private boolean started;
    private boolean closed;

    LoadingTask(Supplier<T> preparation) {
        Objects.requireNonNull(preparation);
        task=new FutureTask<>(preparation::get);
    }

    void start() {
        if(started||closed)return;
        started=true;
        Thread.ofVirtual().name("rally-loading").start(task);
    }

    boolean ready() { return started&&!closed&&task.isDone(); }

    T result() {
        if(!ready())throw new IllegalStateException("Loading task is not ready");
        try { return task.get(); }
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("Loading interrupted",e);}
        catch(ExecutionException e){throw new IllegalStateException("Loading failed",e.getCause());}
    }

    @Override public void close() {
        closed=true;
        task.cancel(true);
    }
}
